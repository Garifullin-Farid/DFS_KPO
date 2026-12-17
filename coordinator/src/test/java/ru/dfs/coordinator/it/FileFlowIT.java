package ru.dfs.coordinator.it;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;

@SpringBootTest(properties = {"storage.nodes=http://fake-node:8081", "storage.chunk-size-bytes=4",
        "cluster.replication-factor=1"})
@AutoConfigureMockMvc
class FileFlowIT {

    private static final byte[] CONTENT = "Привет, хранилище!".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NodeClient client;

    private final Map<Long, byte[]> stored = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        stored.clear();
        doAnswer(inv -> {
            stored.put(inv.getArgument(1), inv.getArgument(2));
            return null;
        }).when(client).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
        when(client.getChunk(anyString(), anyLong())).thenAnswer(inv -> stored.get(inv.getArgument(1)));
        doAnswer(inv -> {
            stored.remove(inv.getArgument(1));
            return null;
        }).when(client).deleteChunk(anyString(), anyLong());
    }

    private String register() throws Exception {
        String email = "file-" + System.nanoTime() + "@example.com";
        MvcResult result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private long upload(String token, String name, byte[] content) throws Exception {
        MvcResult result = mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", name, "text/plain", content))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    @Test
    void uploadListDownloadAndDeleteFile() throws Exception {
        String token = register();
        int expectedChunks = (CONTENT.length + 3) / 4;

        long id = upload(token, "hello.txt", CONTENT);

        mvc.perform(get("/api/files").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("hello.txt"))
                .andExpect(jsonPath("$[0].sizeBytes").value(CONTENT.length));
        mvc.perform(get("/api/files/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks.length()").value(expectedChunks))
                .andExpect(jsonPath("$.chunks[*].nodes[*]", hasItem("http://fake-node:8081")));
        mvc.perform(get("/api/profile").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.usedBytes").value(CONTENT.length));
        mvc.perform(get("/api/nodes").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].address", hasItem("http://fake-node:8081")));

        MvcResult download = mvc.perform(get("/api/files/" + id + "/download")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn();
        assertArrayEquals(CONTENT, download.getResponse().getContentAsByteArray());

        mvc.perform(delete("/api/files/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/files").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/profile").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.usedBytes").value(0));
        assertTrue(stored.isEmpty(), "фрагменты должны быть удалены с узлов");
    }

    @Test
    void otherUserCannotAccessFile() throws Exception {
        String owner = register();
        String stranger = register();
        long id = upload(owner, "private.txt", CONTENT);

        mvc.perform(get("/api/files/" + id).header("Authorization", bearer(stranger)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/files/" + id + "/download").header("Authorization", bearer(stranger)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/files/" + id).header("Authorization", bearer(stranger)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/files").header("Authorization", bearer(stranger)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void filesApiRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/files")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/nodes")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "a.txt", "text/plain", CONTENT)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void failedUploadLeavesNoTraces() throws Exception {
        String token = register();
        doThrow(new NodeException("узел недоступен")).when(client)
                .putChunk(anyString(), anyLong(), any(byte[].class), anyString());

        mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", CONTENT))
                        .header("Authorization", bearer(token)))
                .andExpect(status().isBadGateway());

        mvc.perform(get("/api/files").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/profile").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.usedBytes").value(0));
    }

    @Test
    void swaggerDescriptionIsPublic() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/files']").exists());
    }
}

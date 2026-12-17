package ru.dfs.coordinator.it;

import com.jayway.jsonpath.JsonPath;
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
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeRegistry;
import ru.dfs.coordinator.node.StorageNode;
import ru.dfs.coordinator.node.StorageNodeRepository;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "storage.nodes=http://rep-1:8081,http://rep-2:8081,http://rep-3:8081",
        "storage.chunk-size-bytes=4",
        "cluster.replication-factor=2"})
@AutoConfigureMockMvc
class ReplicationIT {

    private static final byte[] CONTENT = "replicated content".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NodeRegistry registry;

    @Autowired
    private StorageNodeRepository nodes;

    @MockitoBean
    private NodeClient client;

    private final Map<Long, byte[]> stored = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        stored.clear();
        for (int i = 1; i <= 3; i++) {
            registry.heartbeat("http://rep-" + i + ":8081", 1_000_000, 0);
        }
        doAnswer(inv -> {
            stored.put(inv.getArgument(1), inv.getArgument(2));
            return null;
        }).when(client).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
        when(client.getChunk(anyString(), anyLong())).thenAnswer(inv -> stored.get(inv.getArgument(1)));
    }

    private String token() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rep-" + System.nanoTime() + "@example.com\",\"password\":\"password123\"}"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    @Test
    void everyChunkHasTwoCopiesAndSurvivesNodeFailure() throws Exception {
        String auth = "Bearer " + token();
        MvcResult upload = mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "r.txt", "text/plain", CONTENT))
                        .header("Authorization", auth))
                .andExpect(status().isCreated())
                .andReturn();
        Number id = JsonPath.read(upload.getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/files/" + id).header("Authorization", auth))
                .andExpect(jsonPath("$.replication").value("OK"))
                .andExpect(jsonPath("$.chunks[?(@.copies != 2)]").isEmpty());

        StorageNode failed = nodes.findByAddress("http://rep-1:8081").orElseThrow();
        failed.markOffline();
        nodes.save(failed);

        mvc.perform(get("/api/files/" + id).header("Authorization", auth))
                .andExpect(jsonPath("$.replication").value("DEGRADED"));
        MvcResult download = mvc.perform(get("/api/files/" + id + "/download").header("Authorization", auth))
                .andExpect(status().isOk())
                .andReturn();
        assertArrayEquals(CONTENT, download.getResponse().getContentAsByteArray());

        mvc.perform(post("/api/cluster/recover").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.copiesCreated").isNumber());

        mvc.perform(get("/api/files/" + id).header("Authorization", auth))
                .andExpect(jsonPath("$.replication").value("OK"));
    }
}

package ru.dfs.coordinator.it;

import com.jayway.jsonpath.JsonPath;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"storage.nodes=http://fake-node:8081", "app.default-quota-bytes=10"})
@AutoConfigureMockMvc
class UploadQuotaIT {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private NodeClient client;

    private String register() throws Exception {
        String email = "quota-" + System.nanoTime() + "@example.com";
        MvcResult result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    @Test
    void uploadsAreLimitedByQuota() throws Exception {
        String token = register();

        mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "big.bin", "application/octet-stream", new byte[20]))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "a.bin", "application/octet-stream", new byte[8]))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated());
        mvc.perform(multipart("/api/files")
                        .file(new MockMultipartFile("file", "b.bin", "application/octet-stream", new byte[8]))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isPayloadTooLarge());

        mvc.perform(get("/api/profile").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.usedBytes").value(8))
                .andExpect(jsonPath("$.freeBytes").value(2));
    }
}

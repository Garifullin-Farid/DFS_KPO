package ru.dfs.node;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ChunkApiTest {

    private static final String SECRET = "test-node-secret";

    private static Path dir;

    @Autowired
    private MockMvc mvc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        try {
            dir = Files.createTempDirectory("node-test");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        registry.add("node.data-dir", () -> dir.toString());
        registry.add("node.secret", () -> SECRET);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void requestWithoutSecretIsRejected() throws Exception {
        mvc.perform(get("/chunks/1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/info").header("X-Node-Secret", "wrong")).andExpect(status().isUnauthorized());
    }

    @Test
    void chunkLifecycle() throws Exception {
        byte[] data = bytes("hello chunk");

        mvc.perform(put("/chunks/101").header("X-Node-Secret", SECRET)
                        .header("X-Chunk-Sha256", ChunkStore.sha256(data))
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).content(data))
                .andExpect(status().isCreated());

        MvcResult result = mvc.perform(get("/chunks/101").header("X-Node-Secret", SECRET))
                .andExpect(status().isOk())
                .andReturn();
        assertArrayEquals(data, result.getResponse().getContentAsByteArray());

        mvc.perform(get("/chunks/101/checksum").header("X-Node-Secret", SECRET))
                .andExpect(status().isOk());
        mvc.perform(delete("/chunks/101").header("X-Node-Secret", SECRET)).andExpect(status().isNoContent());
        mvc.perform(get("/chunks/101").header("X-Node-Secret", SECRET)).andExpect(status().isNotFound());
        mvc.perform(delete("/chunks/101").header("X-Node-Secret", SECRET)).andExpect(status().isNotFound());
    }

    @Test
    void chunkWithWrongChecksumIsRejected() throws Exception {
        mvc.perform(put("/chunks/102").header("X-Node-Secret", SECRET)
                        .header("X-Chunk-Sha256", "00")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).content(bytes("data")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/chunks/102").header("X-Node-Secret", SECRET)).andExpect(status().isNotFound());
    }

    @Test
    void checksumOfUnknownChunkIsNotFound() throws Exception {
        mvc.perform(get("/chunks/999/checksum").header("X-Node-Secret", SECRET))
                .andExpect(status().isNotFound());
    }

    @Test
    void infoReportsStorageState() throws Exception {
        mvc.perform(get("/info").header("X-Node-Secret", SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks").isNumber())
                .andExpect(jsonPath("$.freeBytes").isNumber())
                .andExpect(jsonPath("$.capacityBytes").isNumber());
    }
}

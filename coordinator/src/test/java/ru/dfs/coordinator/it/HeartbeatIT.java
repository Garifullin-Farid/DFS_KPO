package ru.dfs.coordinator.it;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HeartbeatIT {

    private static final String BODY = "{\"address\":\"http://hb-node:8081\",\"capacityBytes\":1000,\"usedBytes\":10}";

    @Autowired
    private MockMvc mvc;

    @Test
    void heartbeatWithWrongSecretIsRejected() throws Exception {
        mvc.perform(post("/api/internal/nodes/heartbeat").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/internal/nodes/heartbeat").header("X-Node-Secret", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidHeartbeatBodyIsRejected() throws Exception {
        mvc.perform(post("/api/internal/nodes/heartbeat").header("X-Node-Secret", "dev-node-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"address\":\"\",\"capacityBytes\":1,\"usedBytes\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void heartbeatRegistersNodeAndShowsItInNodeList() throws Exception {
        mvc.perform(post("/api/internal/nodes/heartbeat").header("X-Node-Secret", "dev-node-secret")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());

        MvcResult user = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"hb-" + System.nanoTime() + "@example.com\",\"password\":\"password123\"}"))
                .andReturn();
        String token = JsonPath.read(user.getResponse().getContentAsString(), "$.token");

        mvc.perform(get("/api/nodes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].address", hasItem("http://hb-node:8081")));
        mvc.perform(get("/api/cluster").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodesTotal").isNumber())
                .andExpect(jsonPath("$.replicationFactor").value(2));
    }
}

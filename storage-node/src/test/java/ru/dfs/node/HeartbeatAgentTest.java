package ru.dfs.node;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeartbeatAgentTest {

    @TempDir
    Path dir;

    private HttpServer server;
    private int status = 200;
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<String> secret = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/internal/nodes/heartbeat", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            secret.set(exchange.getRequestHeaders().getFirst("X-Node-Secret"));
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private HeartbeatAgent agent(String coordinatorUrl) {
        NodeProperties props = new NodeProperties(dir.toString(), "s3cret", 1000, "http://node-x:8081",
                coordinatorUrl);
        return new HeartbeatAgent(new ChunkStore(dir), props);
    }

    @Test
    void sendsAddressCapacityAndSecret() throws IOException {
        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
        new ChunkStore(dir).write(1, data, ChunkStore.sha256(data));

        assertTrue(agent("http://127.0.0.1:" + server.getAddress().getPort()).send());

        assertEquals("s3cret", secret.get());
        assertTrue(body.get().contains("\"address\":\"http://node-x:8081\""));
        assertTrue(body.get().contains("\"capacityBytes\":1000"));
        assertTrue(body.get().contains("\"usedBytes\":3"));
    }

    @Test
    void returnsFalseWhenCoordinatorRejects() {
        status = 401;

        assertFalse(agent("http://127.0.0.1:" + server.getAddress().getPort()).send());
    }

    @Test
    void returnsFalseWhenCoordinatorIsUnavailable() {
        int port = server.getAddress().getPort();
        server.stop(0);

        assertFalse(agent("http://127.0.0.1:" + port).send());
    }

    @Test
    void doesNothingWithoutCoordinatorUrl() {
        assertFalse(agent("").send());
        assertFalse(agent(null).send());
    }
}

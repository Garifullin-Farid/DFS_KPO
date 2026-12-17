package ru.dfs.coordinator.node;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.dfs.coordinator.config.StorageProperties;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeClientTest {

    private HttpServer server;
    private String address;
    private int status = 200;
    private byte[] responseBody = new byte[0];
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> secret = new AtomicReference<>();
    private final AtomicReference<String> checksumHeader = new AtomicReference<>();
    private final AtomicReference<byte[]> received = new AtomicReference<>();
    private NodeClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        address = "http://127.0.0.1:" + server.getAddress().getPort();
        client = new NodeClient(new StorageProperties("", "node-secret", 1000, 4));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        method.set(exchange.getRequestMethod());
        secret.set(exchange.getRequestHeaders().getFirst("X-Node-Secret"));
        checksumHeader.set(exchange.getRequestHeaders().getFirst("X-Chunk-Sha256"));
        received.set(exchange.getRequestBody().readAllBytes());
        if (responseBody.length == 0) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, responseBody.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(responseBody);
            }
        }
        exchange.close();
    }

    @Test
    void putSendsDataSecretAndChecksum() {
        status = 201;

        client.putChunk(address, 7, "data".getBytes(StandardCharsets.UTF_8), "abc");

        assertEquals("PUT", method.get());
        assertEquals("node-secret", secret.get());
        assertEquals("abc", checksumHeader.get());
        assertArrayEquals("data".getBytes(StandardCharsets.UTF_8), received.get());
    }

    @Test
    void putFailsOnErrorStatus() {
        status = 400;

        assertThrows(NodeException.class, () -> client.putChunk(address, 7, new byte[1], "abc"));
    }

    @Test
    void getReturnsBody() {
        responseBody = "chunk-data".getBytes(StandardCharsets.UTF_8);

        assertArrayEquals(responseBody, client.getChunk(address, 7));
        assertEquals("GET", method.get());
    }

    @Test
    void getFailsWhenChunkIsMissing() {
        status = 404;

        assertThrows(NodeException.class, () -> client.getChunk(address, 7));
    }

    @Test
    void deleteAcceptsNoContentAndNotFound() {
        status = 204;
        client.deleteChunk(address, 7);
        status = 404;
        client.deleteChunk(address, 7);

        assertEquals("DELETE", method.get());
    }

    @Test
    void deleteFailsOnServerError() {
        status = 500;

        assertThrows(NodeException.class, () -> client.deleteChunk(address, 7));
    }

    @Test
    void checksumIsReturnedOrEmptyWhenMissing() {
        responseBody = "abc123\n".getBytes(StandardCharsets.UTF_8);
        assertEquals(Optional.of("abc123"), client.checksum(address, 7));

        status = 404;
        responseBody = new byte[0];
        assertTrue(client.checksum(address, 7).isEmpty());
    }

    @Test
    void checksumFailsOnServerError() {
        status = 500;

        assertThrows(NodeException.class, () -> client.checksum(address, 7));
    }

    @Test
    void unavailableNodeCausesNodeException() {
        server.stop(0);

        assertThrows(NodeException.class, () -> client.getChunk(address, 7));
    }
}

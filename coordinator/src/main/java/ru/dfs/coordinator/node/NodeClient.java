package ru.dfs.coordinator.node;

import org.springframework.stereotype.Component;
import ru.dfs.coordinator.config.StorageProperties;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

@Component
public class NodeClient {

    private static final String SECRET_HEADER = "X-Node-Secret";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private final String secret;

    public NodeClient(StorageProperties props) {
        this.secret = props.nodeSecret();
    }

    public void putChunk(String address, long chunkId, byte[] data, String sha256) {
        HttpRequest request = builder(address, "/chunks/" + chunkId)
                .header("Content-Type", "application/octet-stream")
                .header("X-Chunk-Sha256", sha256)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(data))
                .build();
        HttpResponse<Void> response = send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() / 100 != 2) {
            throw new NodeException("Узел " + address + " вернул код " + response.statusCode());
        }
    }

    public byte[] getChunk(String address, long chunkId) {
        HttpRequest request = builder(address, "/chunks/" + chunkId).GET().build();
        HttpResponse<byte[]> response = send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new NodeException("Узел " + address + " вернул код " + response.statusCode());
        }
        return response.body();
    }

    public void deleteChunk(String address, long chunkId) {
        HttpRequest request = builder(address, "/chunks/" + chunkId).DELETE().build();
        HttpResponse<Void> response = send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() / 100 != 2 && response.statusCode() != 404) {
            throw new NodeException("Узел " + address + " вернул код " + response.statusCode());
        }
    }

    public Optional<String> checksum(String address, long chunkId) {
        HttpRequest request = builder(address, "/chunks/" + chunkId + "/checksum").GET().build();
        HttpResponse<String> response = send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            throw new NodeException("Узел " + address + " вернул код " + response.statusCode());
        }
        return Optional.of(response.body().trim());
    }

    private HttpRequest.Builder builder(String address, String path) {
        return HttpRequest.newBuilder(URI.create(address + path))
                .timeout(Duration.ofSeconds(60))
                .header(SECRET_HEADER, secret);
    }

    private <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
        try {
            return client.send(request, handler);
        } catch (IOException e) {
            throw new NodeException("Узел недоступен: " + request.uri(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NodeException("Запрос к узлу прерван", e);
        }
    }
}

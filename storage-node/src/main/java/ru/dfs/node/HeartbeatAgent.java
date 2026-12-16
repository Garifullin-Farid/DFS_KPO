package ru.dfs.node;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Component
public class HeartbeatAgent {

    private static final Logger LOG = LoggerFactory.getLogger(HeartbeatAgent.class);

    private final ChunkStore store;
    private final NodeProperties props;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public HeartbeatAgent(ChunkStore store, NodeProperties props) {
        this.store = store;
        this.props = props;
    }

    @Scheduled(fixedDelayString = "${node.heartbeat-interval-ms:10000}",
            initialDelayString = "${node.heartbeat-initial-delay-ms:2000}")
    public boolean send() {
        if (props.coordinatorUrl() == null || props.coordinatorUrl().isBlank()) {
            return false;
        }
        try {
            String body = "{\"address\":\"" + props.address() + "\",\"capacityBytes\":" + props.capacityBytes()
                    + ",\"usedBytes\":" + store.usedBytes() + "}";
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create(props.coordinatorUrl() + "/api/internal/nodes/heartbeat"))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("X-Node-Secret", props.secret())
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() / 100 != 2) {
                LOG.warn("Координатор отклонил сигнал жизни: код {}", response.statusCode());
                return false;
            }
            return true;
        } catch (IOException e) {
            LOG.warn("Координатор недоступен: {}", e.getMessage());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}

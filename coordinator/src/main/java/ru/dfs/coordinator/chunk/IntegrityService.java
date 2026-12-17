package ru.dfs.coordinator.chunk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.NodeStatus;

import java.util.Optional;

@Service
public class IntegrityService {

    private static final Logger LOG = LoggerFactory.getLogger(IntegrityService.class);

    public record Result(int checked, int corrupted) {
    }

    private final ChunkReplicaRepository replicas;
    private final NodeClient client;

    public IntegrityService(ChunkReplicaRepository replicas, NodeClient client) {
        this.replicas = replicas;
        this.client = client;
    }

    public Result verifyAll() {
        int checked = 0;
        int corrupted = 0;
        for (ChunkReplica replica : replicas.findAllByStatus(ReplicaStatus.OK)) {
            if (replica.getNode().getStatus() != NodeStatus.ONLINE) {
                continue;
            }
            checked++;
            if (!isValid(replica)) {
                replica.markCorrupted();
                replicas.save(replica);
                corrupted++;
                LOG.warn("Копия фрагмента {} на узле {} повреждена", replica.getChunk().getId(),
                        replica.getNode().getAddress());
            }
        }
        return new Result(checked, corrupted);
    }

    private boolean isValid(ChunkReplica replica) {
        try {
            Optional<String> actual = client.checksum(replica.getNode().getAddress(), replica.getChunk().getId());
            return actual.isPresent() && actual.get().equalsIgnoreCase(replica.getChunk().getSha256());
        } catch (NodeException e) {
            LOG.warn("Не удалось проверить фрагмент {}: {}", replica.getChunk().getId(), e.getMessage());
            return true;
        }
    }
}

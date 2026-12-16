package ru.dfs.coordinator.chunk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.dfs.coordinator.config.ClusterProperties;
import ru.dfs.coordinator.file.Sha256;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.NodeSelector;
import ru.dfs.coordinator.node.NodeStatus;
import ru.dfs.coordinator.node.StorageNode;
import ru.dfs.coordinator.node.StorageNodeRepository;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RecoveryService {

    private static final Logger LOG = LoggerFactory.getLogger(RecoveryService.class);

    private final ChunkRepository chunks;
    private final ChunkReplicaRepository replicas;
    private final StorageNodeRepository nodes;
    private final NodeClient client;
    private final ClusterProperties cluster;
    private final AtomicInteger counter = new AtomicInteger();

    public RecoveryService(ChunkRepository chunks, ChunkReplicaRepository replicas, StorageNodeRepository nodes,
                           NodeClient client, ClusterProperties cluster) {
        this.chunks = chunks;
        this.replicas = replicas;
        this.nodes = nodes;
        this.client = client;
        this.cluster = cluster;
    }

    public long countUnderReplicated() {
        return chunks.findUnderReplicated(cluster.replicationFactor()).size();
    }

    public int recover() {
        List<StorageNode> online = nodes.findByStatus(NodeStatus.ONLINE);
        int created = 0;
        for (Chunk chunk : chunks.findUnderReplicated(cluster.replicationFactor())) {
            created += repair(chunk, online);
        }
        return created;
    }

    private int repair(Chunk chunk, List<StorageNode> online) {
        List<ChunkReplica> all = new ArrayList<>(replicas.findAllByChunkId(chunk.getId()));
        removeCorrupted(all);
        List<ChunkReplica> healthy = all.stream()
                .filter(r -> r.getStatus() == ReplicaStatus.OK && r.getNode().getStatus() == NodeStatus.ONLINE)
                .toList();
        if (healthy.isEmpty()) {
            LOG.error("У фрагмента {} нет доступных копий", chunk.getId());
            return 0;
        }
        Set<Long> holders = new HashSet<>();
        for (ChunkReplica r : all) {
            holders.add(r.getNode().getId());
        }
        List<StorageNode> candidates = online.stream().filter(n -> !holders.contains(n.getId())).toList();
        int missing = cluster.replicationFactor() - healthy.size();
        List<StorageNode> targets = NodeSelector.select(candidates, missing, chunk.getSizeBytes(),
                counter.getAndIncrement());
        if (targets.isEmpty()) {
            return 0;
        }
        byte[] data = readValid(chunk, healthy);
        if (data == null) {
            return 0;
        }
        int created = 0;
        for (StorageNode target : targets) {
            try {
                client.putChunk(target.getAddress(), chunk.getId(), data, chunk.getSha256());
                replicas.save(new ChunkReplica(chunk, target));
                created++;
            } catch (NodeException e) {
                LOG.warn("Не удалось создать копию фрагмента {} на узле {}: {}", chunk.getId(),
                        target.getAddress(), e.getMessage());
            }
        }
        return created;
    }

    private void removeCorrupted(List<ChunkReplica> all) {
        List<ChunkReplica> corrupted = all.stream().filter(r -> r.getStatus() == ReplicaStatus.CORRUPTED).toList();
        for (ChunkReplica r : corrupted) {
            try {
                client.deleteChunk(r.getNode().getAddress(), r.getChunk().getId());
            } catch (NodeException e) {
                LOG.warn("Не удалось удалить повреждённый фрагмент {}: {}", r.getChunk().getId(), e.getMessage());
            }
            replicas.delete(r);
        }
        all.removeAll(corrupted);
    }

    private byte[] readValid(Chunk chunk, List<ChunkReplica> healthy) {
        for (ChunkReplica source : healthy) {
            try {
                byte[] data = client.getChunk(source.getNode().getAddress(), chunk.getId());
                if (data != null && Sha256.hex(data).equals(chunk.getSha256())) {
                    return data;
                }
            } catch (NodeException e) {
                LOG.warn("Не удалось прочитать фрагмент {}: {}", chunk.getId(), e.getMessage());
            }
        }
        return null;
    }
}

package ru.dfs.coordinator.chunk;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.dfs.coordinator.config.ClusterProperties;
import ru.dfs.coordinator.node.NodeStatus;
import ru.dfs.coordinator.node.StorageNodeRepository;

@Tag(name = "Кластер")
@RestController
@RequestMapping("/api/cluster")
public class ClusterController {

    public record ClusterStatus(long nodesTotal, long nodesOnline, long chunks, long underReplicated,
                                int replicationFactor) {
    }

    public record RecoveryResult(int copiesCreated) {
    }

    private final StorageNodeRepository nodes;
    private final ChunkRepository chunks;
    private final RecoveryService recovery;
    private final IntegrityService integrity;
    private final ClusterProperties cluster;

    public ClusterController(StorageNodeRepository nodes, ChunkRepository chunks, RecoveryService recovery,
                             IntegrityService integrity, ClusterProperties cluster) {
        this.nodes = nodes;
        this.chunks = chunks;
        this.recovery = recovery;
        this.integrity = integrity;
        this.cluster = cluster;
    }

    @Operation(summary = "Состояние кластера: узлы, фрагменты, недостающие копии")
    @GetMapping
    public ClusterStatus status() {
        return new ClusterStatus(nodes.count(), nodes.findByStatus(NodeStatus.ONLINE).size(), chunks.count(),
                recovery.countUnderReplicated(), cluster.replicationFactor());
    }

    @Operation(summary = "Запустить восстановление недостающих копий")
    @PostMapping("/recover")
    public RecoveryResult recover() {
        return new RecoveryResult(recovery.recover());
    }

    @Operation(summary = "Запустить проверку целостности копий по контрольным суммам")
    @PostMapping("/verify")
    public IntegrityService.Result verify() {
        return integrity.verifyAll();
    }
}

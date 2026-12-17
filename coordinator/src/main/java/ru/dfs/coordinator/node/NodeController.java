package ru.dfs.coordinator.node;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.dfs.coordinator.chunk.ChunkReplicaRepository;

import java.time.ZoneOffset;
import java.util.List;

@Tag(name = "Узлы хранения")
@RestController
@RequestMapping("/api/nodes")
public class NodeController {

    private final StorageNodeRepository nodes;
    private final ChunkReplicaRepository replicas;

    public NodeController(StorageNodeRepository nodes, ChunkReplicaRepository replicas) {
        this.nodes = nodes;
        this.replicas = replicas;
    }

    @Operation(summary = "Список узлов хранения: состояние, занятое место, число фрагментов")
    @GetMapping
    public List<NodeResponse> list() {
        return nodes.findAll().stream()
                .map(n -> new NodeResponse(n.getId(), n.getAddress(), n.getStatus(), n.getCapacityBytes(),
                        n.getUsedBytes(), replicas.countByNodeId(n.getId()),
                        n.getLastHeartbeat() == null ? null : n.getLastHeartbeat().toInstant(ZoneOffset.UTC)))
                .toList();
    }
}

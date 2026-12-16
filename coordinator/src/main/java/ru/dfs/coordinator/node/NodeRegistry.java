package ru.dfs.coordinator.node;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.dfs.coordinator.config.ClusterProperties;

import java.time.LocalDateTime;

@Service
public class NodeRegistry {

    private final StorageNodeRepository nodes;
    private final ClusterProperties props;

    public NodeRegistry(StorageNodeRepository nodes, ClusterProperties props) {
        this.nodes = nodes;
        this.props = props;
    }

    @Transactional
    public StorageNode heartbeat(String address, long capacityBytes, long usedBytes) {
        StorageNode node = nodes.findByAddress(address).orElseGet(() -> new StorageNode(address, capacityBytes));
        node.heartbeat(capacityBytes, usedBytes);
        return nodes.save(node);
    }

    @Transactional
    public int markStaleOffline(LocalDateTime now) {
        int count = 0;
        for (StorageNode node : nodes.findByStatus(NodeStatus.ONLINE)) {
            LocalDateTime last = node.getLastHeartbeat() != null ? node.getLastHeartbeat() : node.getCreatedAt();
            if (last.plusSeconds(props.offlineAfterSeconds()).isBefore(now)) {
                node.markOffline();
                nodes.save(node);
                count++;
            }
        }
        return count;
    }
}

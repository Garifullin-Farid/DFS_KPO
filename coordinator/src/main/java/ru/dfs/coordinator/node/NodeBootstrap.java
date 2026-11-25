package ru.dfs.coordinator.node;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import ru.dfs.coordinator.config.StorageProperties;

@Component
public class NodeBootstrap implements ApplicationRunner {

    private final StorageNodeRepository nodes;
    private final StorageProperties props;

    public NodeBootstrap(StorageNodeRepository nodes, StorageProperties props) {
        this.nodes = nodes;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (props.nodes() == null) {
            return;
        }
        for (String part : props.nodes().split(",")) {
            String address = part.trim();
            if (!address.isEmpty() && !nodes.existsByAddress(address)) {
                nodes.save(new StorageNode(address, props.nodeCapacityBytes()));
            }
        }
    }
}

package ru.dfs.coordinator.chunk;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.dfs.coordinator.node.NodeRegistry;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Component
@ConditionalOnProperty(prefix = "cluster", name = "scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ClusterJobs {

    private final NodeRegistry registry;
    private final RecoveryService recovery;
    private final IntegrityService integrity;

    public ClusterJobs(NodeRegistry registry, RecoveryService recovery, IntegrityService integrity) {
        this.registry = registry;
        this.recovery = recovery;
        this.integrity = integrity;
    }

    @Scheduled(fixedDelayString = "${cluster.monitor-interval-ms:10000}",
            initialDelayString = "${cluster.monitor-interval-ms:10000}")
    public void monitorNodes() {
        registry.markStaleOffline(LocalDateTime.now(ZoneOffset.UTC));
    }

    @Scheduled(fixedDelayString = "${cluster.recovery-interval-ms:30000}",
            initialDelayString = "${cluster.recovery-interval-ms:30000}")
    public void recoverCopies() {
        recovery.recover();
    }

    @Scheduled(fixedDelayString = "${cluster.integrity-interval-ms:600000}",
            initialDelayString = "${cluster.integrity-interval-ms:600000}")
    public void verifyIntegrity() {
        integrity.verifyAll();
    }
}

package ru.dfs.coordinator.node;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import ru.dfs.coordinator.config.ClusterProperties;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NodeRegistryTest {

    @Mock
    private StorageNodeRepository nodes;

    private NodeRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new NodeRegistry(nodes, new ClusterProperties(2, 30));
        when(nodes.save(any(StorageNode.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void unknownNodeIsRegisteredOnFirstHeartbeat() {
        when(nodes.findByAddress("http://n1")).thenReturn(Optional.empty());

        StorageNode node = registry.heartbeat("http://n1", 1000, 100);

        assertEquals("http://n1", node.getAddress());
        assertEquals(NodeStatus.ONLINE, node.getStatus());
        assertEquals(100, node.getUsedBytes());
        assertNotNull(node.getLastHeartbeat());
    }

    @Test
    void heartbeatBringsOfflineNodeBack() {
        StorageNode node = new StorageNode("http://n1", 1000);
        node.markOffline();
        when(nodes.findByAddress("http://n1")).thenReturn(Optional.of(node));

        registry.heartbeat("http://n1", 2000, 500);

        assertEquals(NodeStatus.ONLINE, node.getStatus());
        assertEquals(2000, node.getCapacityBytes());
    }

    @Test
    void nodeWithoutRecentHeartbeatBecomesOffline() {
        StorageNode silent = new StorageNode("http://silent", 1000);
        silent.heartbeat(1000, 0);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(silent));

        int marked = registry.markStaleOffline(LocalDateTime.now(ZoneOffset.UTC).plusSeconds(31));

        assertEquals(1, marked);
        assertEquals(NodeStatus.OFFLINE, silent.getStatus());
    }

    @Test
    void nodeWithFreshHeartbeatStaysOnline() {
        StorageNode alive = new StorageNode("http://alive", 1000);
        alive.heartbeat(1000, 0);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(alive));

        int marked = registry.markStaleOffline(LocalDateTime.now(ZoneOffset.UTC).plusSeconds(5));

        assertEquals(0, marked);
        assertEquals(NodeStatus.ONLINE, alive.getStatus());
        verify(nodes, never()).save(any(StorageNode.class));
    }

    @Test
    void seededNodeWithoutHeartbeatIsMeasuredFromCreation() {
        StorageNode seeded = new StorageNode("http://seeded", 1000);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(seeded));

        assertEquals(1, registry.markStaleOffline(LocalDateTime.now(ZoneOffset.UTC).plusSeconds(60)));
    }
}

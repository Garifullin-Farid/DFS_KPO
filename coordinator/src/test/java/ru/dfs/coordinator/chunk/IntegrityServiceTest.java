package ru.dfs.coordinator.chunk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.StorageNode;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IntegrityServiceTest {

    @Mock
    private ChunkReplicaRepository replicas;
    @Mock
    private NodeClient client;

    private IntegrityService service;
    private Chunk chunk;
    private StorageNode node;

    @BeforeEach
    void setUp() {
        service = new IntegrityService(replicas, client);
        chunk = new Chunk(null, 0, 4, "abc123");
        ReflectionTestUtils.setField(chunk, "id", 10L);
        node = new StorageNode("http://n1", 1000);
    }

    @Test
    void validCopyStaysOk() {
        ChunkReplica replica = new ChunkReplica(chunk, node);
        when(replicas.findAllByStatus(ReplicaStatus.OK)).thenReturn(List.of(replica));
        when(client.checksum("http://n1", 10L)).thenReturn(Optional.of("ABC123"));

        IntegrityService.Result result = service.verifyAll();

        assertEquals(1, result.checked());
        assertEquals(0, result.corrupted());
        verify(replicas, never()).save(any(ChunkReplica.class));
    }

    @Test
    void copyWithDifferentChecksumIsMarkedCorrupted() {
        ChunkReplica replica = new ChunkReplica(chunk, node);
        when(replicas.findAllByStatus(ReplicaStatus.OK)).thenReturn(List.of(replica));
        when(client.checksum("http://n1", 10L)).thenReturn(Optional.of("deadbeef"));

        assertEquals(1, service.verifyAll().corrupted());
        assertEquals(ReplicaStatus.CORRUPTED, replica.getStatus());
        verify(replicas).save(replica);
    }

    @Test
    void missingChunkOnNodeIsCorrupted() {
        when(replicas.findAllByStatus(ReplicaStatus.OK)).thenReturn(List.of(new ChunkReplica(chunk, node)));
        when(client.checksum(anyString(), anyLong())).thenReturn(Optional.empty());

        assertEquals(1, service.verifyAll().corrupted());
    }

    @Test
    void unreachableNodeIsNotTreatedAsCorruption() {
        ChunkReplica replica = new ChunkReplica(chunk, node);
        when(replicas.findAllByStatus(ReplicaStatus.OK)).thenReturn(List.of(replica));
        when(client.checksum(anyString(), anyLong())).thenThrow(new NodeException("недоступен"));

        assertEquals(0, service.verifyAll().corrupted());
        assertEquals(ReplicaStatus.OK, replica.getStatus());
    }

    @Test
    void copiesOnOfflineNodesAreNotChecked() {
        node.markOffline();
        when(replicas.findAllByStatus(ReplicaStatus.OK)).thenReturn(List.of(new ChunkReplica(chunk, node)));

        assertEquals(0, service.verifyAll().checked());
        verify(client, never()).checksum(anyString(), anyLong());
    }
}

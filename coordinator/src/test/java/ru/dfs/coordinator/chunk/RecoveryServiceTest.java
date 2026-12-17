package ru.dfs.coordinator.chunk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import ru.dfs.coordinator.config.ClusterProperties;
import ru.dfs.coordinator.file.Sha256;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.NodeStatus;
import ru.dfs.coordinator.node.StorageNode;
import ru.dfs.coordinator.node.StorageNodeRepository;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RecoveryServiceTest {

    private static final byte[] DATA = "abcd".getBytes(StandardCharsets.UTF_8);

    @Mock
    private ChunkRepository chunks;
    @Mock
    private ChunkReplicaRepository replicas;
    @Mock
    private StorageNodeRepository nodes;
    @Mock
    private NodeClient client;

    private RecoveryService service;
    private StorageNode n1;
    private StorageNode n2;
    private StorageNode n3;
    private Chunk chunk;

    private static StorageNode node(long id, String address) {
        StorageNode node = new StorageNode(address, 1000);
        ReflectionTestUtils.setField(node, "id", id);
        return node;
    }

    @BeforeEach
    void setUp() {
        service = new RecoveryService(chunks, replicas, nodes, client, new ClusterProperties(2, 30));
        n1 = node(1, "http://n1");
        n2 = node(2, "http://n2");
        n3 = node(3, "http://n3");
        chunk = new Chunk(null, 0, 4, Sha256.hex(DATA));
        ReflectionTestUtils.setField(chunk, "id", 10L);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(n1, n2, n3));
        when(chunks.findUnderReplicated(2L)).thenReturn(List.of(chunk));
        when(client.getChunk(anyString(), anyLong())).thenReturn(DATA);
    }

    @Test
    void missingCopyIsCreatedOnNodeWithoutThisChunk() {
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));

        assertEquals(1, service.recover());
        verify(client).putChunk(any(String.class), eq(10L), any(byte[].class), eq(Sha256.hex(DATA)));
        verify(replicas).save(any(ChunkReplica.class));
    }

    @Test
    void newCopyNeverGoesToNodeThatAlreadyHoldsChunk() {
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(n1, n2));

        service.recover();

        verify(client).putChunk(eq("http://n2"), eq(10L), any(byte[].class), anyString());
        verify(client, never()).putChunk(eq("http://n1"), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void copiesOnOfflineNodesAreNotCountedAsHealthy() {
        n2.markOffline();
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(
                new ChunkReplica(chunk, n1), new ChunkReplica(chunk, n2)));

        assertEquals(1, service.recover());
        verify(client).putChunk(eq("http://n3"), eq(10L), any(byte[].class), anyString());
    }

    @Test
    void chunkWithoutHealthyCopyIsSkipped() {
        n1.markOffline();
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));

        assertEquals(0, service.recover());
        verify(client, never()).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void corruptedCopyIsRemovedAndReplaced() {
        ChunkReplica bad = new ChunkReplica(chunk, n2);
        bad.markCorrupted();
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1), bad));
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(n1, n2));

        assertEquals(1, service.recover());
        verify(client).deleteChunk("http://n2", 10L);
        verify(replicas).delete(bad);
        verify(client).putChunk(eq("http://n2"), eq(10L), any(byte[].class), anyString());
    }

    @Test
    void sourceWithWrongChecksumIsNotCopied() {
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));
        when(client.getChunk("http://n1", 10L)).thenReturn("xxxx".getBytes(StandardCharsets.UTF_8));

        assertEquals(0, service.recover());
        verify(client, never()).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void failedWriteDoesNotCreateReplicaRecord() {
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));
        doThrow(new NodeException("сбой")).when(client).putChunk(anyString(), anyLong(), any(byte[].class),
                anyString());

        assertEquals(0, service.recover());
        verify(replicas, never()).save(any(ChunkReplica.class));
    }

    @Test
    void unreadableSourceIsSkipped() {
        when(replicas.findAllByChunkId(10L)).thenReturn(List.of(new ChunkReplica(chunk, n1)));
        when(client.getChunk(anyString(), anyLong())).thenThrow(new NodeException("недоступен"));

        assertEquals(0, service.recover());
    }

    @Test
    void underReplicatedChunksAreCounted() {
        assertEquals(1, service.countUnderReplicated());
    }
}

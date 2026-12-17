package ru.dfs.coordinator.file;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import ru.dfs.coordinator.chunk.Chunk;
import ru.dfs.coordinator.chunk.ChunkReplica;
import ru.dfs.coordinator.chunk.ChunkReplicaRepository;
import ru.dfs.coordinator.chunk.ChunkRepository;
import ru.dfs.coordinator.common.ApiException;
import ru.dfs.coordinator.config.ClusterProperties;
import ru.dfs.coordinator.config.StorageProperties;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.NodeStatus;
import ru.dfs.coordinator.node.StorageNode;
import ru.dfs.coordinator.node.StorageNodeRepository;
import ru.dfs.coordinator.profile.QuotaService;
import ru.dfs.coordinator.user.UserRepository;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FileServiceTest {

    @Mock
    private FileEntryRepository files;
    @Mock
    private ChunkRepository chunks;
    @Mock
    private ChunkReplicaRepository replicas;
    @Mock
    private StorageNodeRepository nodes;
    @Mock
    private UserRepository users;
    @Mock
    private QuotaService quotaService;
    @Mock
    private NodeClient client;

    private final AtomicLong ids = new AtomicLong();
    private FileService service;

    @BeforeEach
    void setUp() {
        service = serviceWith(1);
        when(files.save(any(FileEntry.class))).thenAnswer(inv -> inv.getArgument(0));
        when(chunks.save(any(Chunk.class))).thenAnswer(inv -> {
            Chunk chunk = inv.getArgument(0);
            ReflectionTestUtils.setField(chunk, "id", ids.incrementAndGet());
            return chunk;
        });
        when(quotaService.tryReserve(anyLong(), anyLong())).thenReturn(true);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(node("http://n1"), node("http://n2")));
    }

    private FileService serviceWith(int replicationFactor) {
        return new FileService(files, chunks, replicas, nodes, users, quotaService, client,
                new StorageProperties("", "secret", 1000, 4), new ClusterProperties(replicationFactor, 30));
    }

    private static StorageNode node(String address) {
        return new StorageNode(address, 1000);
    }

    private static Chunk chunk(long id, int index, String sha256) {
        Chunk chunk = new Chunk(null, index, 4, sha256);
        ReflectionTestUtils.setField(chunk, "id", id);
        return chunk;
    }

    private static MockMultipartFile upload(String name, int size) {
        return new MockMultipartFile("file", name, "application/octet-stream", new byte[size]);
    }

    private FileEntry readyEntry(long size) {
        FileEntry entry = new FileEntry(null, "a.txt");
        entry.markReady(size, "hash");
        when(files.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.of(entry));
        return entry;
    }

    @Test
    void uploadSplitsFileAndSpreadsChunksOverNodes() {
        FileResponse response = service.upload(1L, upload("data.bin", 10));

        assertEquals("data.bin", response.name());
        assertEquals(10, response.sizeBytes());
        verify(client, times(2)).putChunk(eq("http://n1"), anyLong(), any(byte[].class), anyString());
        verify(client, times(1)).putChunk(eq("http://n2"), anyLong(), any(byte[].class), anyString());
        verify(replicas, times(3)).save(any(ChunkReplica.class));
    }

    @Test
    void emptyFileHasNoChunks() {
        FileResponse response = service.upload(1L, upload("empty.txt", 0));

        assertEquals(0, response.sizeBytes());
        verify(client, never()).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void fileNameIsCleanedFromPathSeparators() {
        FileResponse response = service.upload(1L, upload("../dir\\evil.txt", 1));

        assertEquals(".._dir_evil.txt", response.name());
    }

    @Test
    void uploadRollsBackWhenNodeFails() {
        doNothing().doThrow(new NodeException("узел недоступен"))
                .when(client).putChunk(anyString(), anyLong(), any(byte[].class), anyString());

        ApiException error = assertThrows(ApiException.class, () -> service.upload(1L, upload("data.bin", 10)));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        verify(quotaService).release(1L, 10);
        verify(client, times(1)).deleteChunk(anyString(), anyLong());
        verify(files).deleteById(any());
    }

    @Test
    void uploadIsRejectedWhenQuotaIsExceeded() {
        when(quotaService.tryReserve(anyLong(), anyLong())).thenReturn(false);

        ApiException error = assertThrows(ApiException.class, () -> service.upload(1L, upload("data.bin", 10)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatus());
        verify(files, never()).save(any(FileEntry.class));
        verify(client, never()).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void uploadIsRejectedWithoutOnlineNodes() {
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of());

        ApiException error = assertThrows(ApiException.class, () -> service.upload(1L, upload("data.bin", 10)));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        verify(quotaService, never()).tryReserve(anyLong(), anyLong());
    }

    @Test
    void downloadPlanContainsChunksInOrder() {
        readyEntry(8);
        ChunkReplica first = new ChunkReplica(chunk(1, 0, "h1"), node("http://n1"));
        ChunkReplica second = new ChunkReplica(chunk(2, 1, "h2"), node("http://n2"));
        when(replicas.findAllByFileId(5L)).thenReturn(List.of(first, second));
        when(chunks.countByFileId(5L)).thenReturn(2L);

        FileService.DownloadPlan plan = service.prepareDownload(1L, 5L);

        assertEquals(2, plan.chunks().size());
        assertEquals(1L, plan.chunks().get(0).chunkId());
        assertEquals(List.of("http://n2"), plan.chunks().get(1).addresses());
    }

    @Test
    void downloadIsRefusedWhenChunkHasNoCopy() {
        readyEntry(8);
        when(replicas.findAllByFileId(5L))
                .thenReturn(List.of(new ChunkReplica(chunk(1, 0, "h1"), node("http://n1"))));
        when(chunks.countByFileId(5L)).thenReturn(2L);

        ApiException error = assertThrows(ApiException.class, () -> service.prepareDownload(1L, 5L));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
    }

    @Test
    void foreignFileIsNotFound() {
        readyEntry(8);

        ApiException error = assertThrows(ApiException.class, () -> service.prepareDownload(2L, 5L));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }

    @Test
    void downloadFallsBackToNextCopyWhenChecksumDiffers() throws IOException {
        byte[] good = "abcd".getBytes(StandardCharsets.UTF_8);
        when(client.getChunk("http://bad", 1L)).thenReturn("xxxx".getBytes(StandardCharsets.UTF_8));
        when(client.getChunk("http://good", 1L)).thenReturn(good);
        FileService.DownloadPlan plan = new FileService.DownloadPlan("a.txt", 4, List.of(
                new FileService.ChunkRef(1L, Sha256.hex(good), List.of("http://bad", "http://good"))));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        service.writeTo(plan, out);

        assertArrayEquals(good, out.toByteArray());
    }

    @Test
    void downloadFallsBackWhenNodeIsUnavailable() throws IOException {
        byte[] good = "abcd".getBytes(StandardCharsets.UTF_8);
        when(client.getChunk("http://down", 1L)).thenThrow(new NodeException("недоступен"));
        when(client.getChunk("http://good", 1L)).thenReturn(good);
        FileService.DownloadPlan plan = new FileService.DownloadPlan("a.txt", 4, List.of(
                new FileService.ChunkRef(1L, Sha256.hex(good), List.of("http://down", "http://good"))));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        service.writeTo(plan, out);

        assertArrayEquals(good, out.toByteArray());
    }

    @Test
    void downloadFailsWhenNoCopyIsValid() {
        when(client.getChunk("http://bad", 1L)).thenReturn("xxxx".getBytes(StandardCharsets.UTF_8));
        FileService.DownloadPlan plan = new FileService.DownloadPlan("a.txt", 4, List.of(
                new FileService.ChunkRef(1L, Sha256.hex("abcd".getBytes(StandardCharsets.UTF_8)),
                        List.of("http://bad"))));

        assertThrows(IOException.class, () -> service.writeTo(plan, new ByteArrayOutputStream()));
    }

    @Test
    void deleteRemovesChunksFromNodesAndReleasesQuota() {
        FileEntry entry = readyEntry(4);
        when(replicas.findAllByFileId(5L))
                .thenReturn(List.of(new ChunkReplica(chunk(7, 0, "h"), node("http://n1"))));

        service.delete(1L, 5L);

        verify(client).deleteChunk("http://n1", 7L);
        verify(files).delete(entry);
        verify(quotaService).release(1L, 4L);
    }

    @Test
    void deleteWorksEvenIfNodeIsUnavailable() {
        FileEntry entry = readyEntry(4);
        when(replicas.findAllByFileId(5L))
                .thenReturn(List.of(new ChunkReplica(chunk(7, 0, "h"), node("http://n1"))));
        doThrow(new NodeException("недоступен")).when(client).deleteChunk(anyString(), anyLong());

        service.delete(1L, 5L);

        verify(files).delete(entry);
        verify(quotaService).release(1L, 4L);
    }

    @Test
    void replicationFactorTwoWritesEveryChunkToBothNodes() {
        service = serviceWith(2);

        service.upload(1L, upload("data.bin", 10));

        verify(client, times(3)).putChunk(eq("http://n1"), anyLong(), any(byte[].class), anyString());
        verify(client, times(3)).putChunk(eq("http://n2"), anyLong(), any(byte[].class), anyString());
        verify(replicas, times(6)).save(any(ChunkReplica.class));
    }

    @Test
    void uploadSucceedsWithSingleCopyWhenOneNodeFails() {
        service = serviceWith(2);
        doThrow(new NodeException("узел недоступен"))
                .when(client).putChunk(eq("http://n2"), anyLong(), any(byte[].class), anyString());

        FileResponse response = service.upload(1L, upload("data.bin", 10));

        assertEquals(10, response.sizeBytes());
        verify(replicas, times(3)).save(any(ChunkReplica.class));
    }

    @Test
    void failedWriteIsRetriedOnce() {
        doThrow(new NodeException("сбой")).doNothing()
                .when(client).putChunk(anyString(), anyLong(), any(byte[].class), anyString());

        FileResponse response = service.upload(1L, upload("small.bin", 3));

        assertEquals(3, response.sizeBytes());
        verify(client, times(2)).putChunk(anyString(), anyLong(), any(byte[].class), anyString());
    }

    @Test
    void uploadFailsWhenNoNodeHasFreeSpace() {
        StorageNode full = node("http://full");
        full.heartbeat(1000, 1000);
        when(nodes.findByStatus(NodeStatus.ONLINE)).thenReturn(List.of(full));

        ApiException error = assertThrows(ApiException.class, () -> service.upload(1L, upload("data.bin", 10)));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        verify(quotaService).release(1L, 10);
    }

    @Test
    void listWithoutQueryReturnsAllReadyFiles() {
        FileEntry entry = new FileEntry(null, "a.txt");
        entry.markReady(1, "h");
        when(files.findByOwnerIdAndStatusOrderByCreatedAtDesc(1L, FileStatus.READY)).thenReturn(List.of(entry));

        assertEquals(1, service.list(1L, null).size());
        assertEquals(1, service.list(1L, "  ").size());
    }

    @Test
    void listWithQuerySearchesByName() {
        FileEntry entry = new FileEntry(null, "Report.pdf");
        entry.markReady(1, "h");
        when(files.findByOwnerIdAndStatusAndNameContainingIgnoreCaseOrderByCreatedAtDesc(1L, FileStatus.READY, "rep"))
                .thenReturn(List.of(entry));

        List<FileResponse> found = service.list(1L, " rep ");

        assertEquals(1, found.size());
        assertEquals("Report.pdf", found.get(0).name());
    }

    @Test
    void detailsShowCopiesAndDegradedReplication() {
        service = serviceWith(2);
        readyEntry(8);
        Chunk first = chunk(1, 0, "h1");
        Chunk second = chunk(2, 1, "h2");
        StorageNode n1 = node("http://n1");
        StorageNode n2 = node("http://n2");
        when(chunks.findByFileIdOrderByChunkIndex(5L)).thenReturn(List.of(first, second));
        when(replicas.findAllByFileId(5L)).thenReturn(List.of(
                new ChunkReplica(first, n1), new ChunkReplica(first, n2), new ChunkReplica(second, n1)));

        FileDetailsResponse details = service.details(1L, 5L);

        assertEquals("DEGRADED", details.replication());
        assertEquals(2, details.chunks().get(0).copies());
        assertEquals(1, details.chunks().get(1).copies());
    }

    @Test
    void detailsIgnoreCopiesOnOfflineNodes() {
        readyEntry(4);
        Chunk first = chunk(1, 0, "h1");
        StorageNode offline = node("http://off");
        offline.markOffline();
        when(chunks.findByFileIdOrderByChunkIndex(5L)).thenReturn(List.of(first));
        when(replicas.findAllByFileId(5L)).thenReturn(List.of(new ChunkReplica(first, offline)));

        FileDetailsResponse details = service.details(1L, 5L);

        assertEquals(0, details.chunks().get(0).copies());
        assertEquals("DEGRADED", details.replication());
    }

    @Test
    void downloadSkipsCopiesOnOfflineNodes() {
        readyEntry(4);
        StorageNode offline = node("http://off");
        offline.markOffline();
        Chunk first = chunk(1, 0, "h1");
        when(replicas.findAllByFileId(5L)).thenReturn(List.of(
                new ChunkReplica(first, offline), new ChunkReplica(first, node("http://n1"))));
        when(chunks.countByFileId(5L)).thenReturn(1L);

        FileService.DownloadPlan plan = service.prepareDownload(1L, 5L);

        assertEquals(List.of("http://n1"), plan.chunks().get(0).addresses());
    }
}

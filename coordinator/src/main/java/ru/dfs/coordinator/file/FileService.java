package ru.dfs.coordinator.file;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.dfs.coordinator.chunk.Chunk;
import ru.dfs.coordinator.chunk.ChunkReplica;
import ru.dfs.coordinator.chunk.ChunkReplicaRepository;
import ru.dfs.coordinator.chunk.ChunkRepository;
import ru.dfs.coordinator.chunk.ReplicaStatus;
import ru.dfs.coordinator.common.ApiException;
import ru.dfs.coordinator.config.ClusterProperties;
import ru.dfs.coordinator.config.StorageProperties;
import ru.dfs.coordinator.node.NodeClient;
import ru.dfs.coordinator.node.NodeException;
import ru.dfs.coordinator.node.NodeSelector;
import ru.dfs.coordinator.node.NodeStatus;
import ru.dfs.coordinator.node.StorageNode;
import ru.dfs.coordinator.node.StorageNodeRepository;
import ru.dfs.coordinator.profile.QuotaService;
import ru.dfs.coordinator.user.UserRepository;

import java.io.IOException;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class FileService {

    private static final Logger LOG = LoggerFactory.getLogger(FileService.class);

    private final FileEntryRepository files;
    private final ChunkRepository chunks;
    private final ChunkReplicaRepository replicas;
    private final StorageNodeRepository nodes;
    private final UserRepository users;
    private final QuotaService quotaService;
    private final NodeClient client;
    private final StorageProperties props;
    private final ClusterProperties cluster;
    private final AtomicInteger counter = new AtomicInteger();

    public FileService(FileEntryRepository files, ChunkRepository chunks, ChunkReplicaRepository replicas,
                       StorageNodeRepository nodes, UserRepository users, QuotaService quotaService,
                       NodeClient client, StorageProperties props, ClusterProperties cluster) {
        this.files = files;
        this.chunks = chunks;
        this.replicas = replicas;
        this.nodes = nodes;
        this.users = users;
        this.quotaService = quotaService;
        this.client = client;
        this.props = props;
        this.cluster = cluster;
    }

    public record ChunkRef(long chunkId, String sha256, List<String> addresses) {
    }

    public record DownloadPlan(String name, long size, List<ChunkRef> chunks) {
    }

    private record Placed(long chunkId, String address) {
    }

    public FileResponse upload(long userId, MultipartFile file) {
        String name = cleanName(file.getOriginalFilename());
        long size = file.getSize();
        List<StorageNode> online = nodes.findByStatus(NodeStatus.ONLINE);
        if (online.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Нет доступных узлов хранения");
        }
        if (!quotaService.tryReserve(userId, size)) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Недостаточно места в хранилище");
        }
        FileEntry entry;
        try {
            entry = files.save(new FileEntry(users.getReferenceById(userId), name));
        } catch (RuntimeException e) {
            quotaService.release(userId, size);
            throw e;
        }
        List<Placed> placed = new ArrayList<>();
        try {
            MessageDigest fileDigest = Sha256.newDigest();
            ChunkReader reader = new ChunkReader(file.getInputStream(), props.chunkSizeBytes());
            long total = 0;
            int index = 0;
            byte[] data = reader.next();
            while (data != null) {
                fileDigest.update(data);
                total += data.length;
                String sha = Sha256.hex(data);
                Chunk chunk = chunks.save(new Chunk(entry, index, data.length, sha));
                List<StorageNode> targets = NodeSelector.select(online, cluster.replicationFactor(), data.length,
                        counter.getAndIncrement());
                int saved = 0;
                for (StorageNode node : targets) {
                    if (putWithRetry(node.getAddress(), chunk.getId(), data, sha)) {
                        replicas.save(new ChunkReplica(chunk, node));
                        placed.add(new Placed(chunk.getId(), node.getAddress()));
                        saved++;
                    }
                }
                if (saved == 0) {
                    throw new IOException("Не удалось записать фрагмент ни на один узел");
                }
                index++;
                data = reader.next();
            }
            entry.markReady(total, HexFormat.of().formatHex(fileDigest.digest()));
            entry = files.save(entry);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Загрузка файла {} не удалась: {}", name, e.getMessage());
            rollback(entry.getId(), placed);
            quotaService.release(userId, size);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Не удалось сохранить файл на узлах хранения");
        }
        return toResponse(entry);
    }

    public List<FileResponse> list(long userId, String query) {
        List<FileEntry> found = query == null || query.isBlank()
                ? files.findByOwnerIdAndStatusOrderByCreatedAtDesc(userId, FileStatus.READY)
                : files.findByOwnerIdAndStatusAndNameContainingIgnoreCaseOrderByCreatedAtDesc(
                        userId, FileStatus.READY, query.trim());
        return found.stream().map(FileService::toResponse).toList();
    }

    public FileDetailsResponse details(long userId, long fileId) {
        FileEntry entry = findOwned(userId, fileId);
        Map<Long, List<String>> available = new HashMap<>();
        for (ChunkReplica r : replicas.findAllByFileId(fileId)) {
            if (r.getStatus() == ReplicaStatus.OK && r.getNode().getStatus() == NodeStatus.ONLINE) {
                available.computeIfAbsent(r.getChunk().getId(), k -> new ArrayList<>())
                        .add(r.getNode().getAddress());
            }
        }
        List<ChunkInfo> infos = new ArrayList<>();
        int minCopies = Integer.MAX_VALUE;
        for (Chunk c : chunks.findByFileIdOrderByChunkIndex(fileId)) {
            List<String> addresses = available.getOrDefault(c.getId(), List.of());
            minCopies = Math.min(minCopies, addresses.size());
            infos.add(new ChunkInfo(c.getChunkIndex(), c.getId(), c.getSizeBytes(), c.getSha256(), addresses,
                    addresses.size()));
        }
        String replication = infos.isEmpty() || minCopies >= cluster.replicationFactor() ? "OK" : "DEGRADED";
        return new FileDetailsResponse(entry.getId(), entry.getName(), entry.getSizeBytes(), entry.getSha256(),
                entry.getCreatedAt().toInstant(ZoneOffset.UTC), replication, infos);
    }

    public DownloadPlan prepareDownload(long userId, long fileId) {
        FileEntry entry = findOwned(userId, fileId);
        if (entry.getStatus() != FileStatus.READY) {
            throw new ApiException(HttpStatus.CONFLICT, "Файл ещё загружается");
        }
        Map<Long, List<String>> addresses = new LinkedHashMap<>();
        Map<Long, String> hashes = new HashMap<>();
        for (ChunkReplica r : replicas.findAllByFileId(fileId)) {
            if (r.getStatus() == ReplicaStatus.OK && r.getNode().getStatus() == NodeStatus.ONLINE) {
                Chunk c = r.getChunk();
                hashes.put(c.getId(), c.getSha256());
                addresses.computeIfAbsent(c.getId(), k -> new ArrayList<>()).add(r.getNode().getAddress());
            }
        }
        if (addresses.size() != chunks.countByFileId(fileId)) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Часть данных файла недоступна");
        }
        List<ChunkRef> refs = new ArrayList<>();
        for (Map.Entry<Long, List<String>> e : addresses.entrySet()) {
            refs.add(new ChunkRef(e.getKey(), hashes.get(e.getKey()), e.getValue()));
        }
        return new DownloadPlan(entry.getName(), entry.getSizeBytes(), refs);
    }

    public void writeTo(DownloadPlan plan, OutputStream out) throws IOException {
        for (ChunkRef ref : plan.chunks()) {
            out.write(fetch(ref));
        }
        out.flush();
    }

    public void delete(long userId, long fileId) {
        FileEntry entry = findOwned(userId, fileId);
        for (ChunkReplica r : replicas.findAllByFileId(fileId)) {
            try {
                client.deleteChunk(r.getNode().getAddress(), r.getChunk().getId());
            } catch (NodeException e) {
                LOG.warn("Не удалось удалить фрагмент {}: {}", r.getChunk().getId(), e.getMessage());
            }
        }
        files.delete(entry);
        quotaService.release(userId, entry.getSizeBytes());
    }

    private byte[] fetch(ChunkRef ref) throws IOException {
        for (String address : ref.addresses()) {
            try {
                byte[] data = client.getChunk(address, ref.chunkId());
                if (Sha256.hex(data).equals(ref.sha256())) {
                    return data;
                }
                LOG.warn("Контрольная сумма фрагмента {} на узле {} не совпала", ref.chunkId(), address);
            } catch (NodeException e) {
                LOG.warn("Фрагмент {} недоступен на узле {}: {}", ref.chunkId(), address, e.getMessage());
            }
        }
        throw new IOException("Фрагмент " + ref.chunkId() + " недоступен");
    }

    private boolean putWithRetry(String address, long chunkId, byte[] data, String sha256) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                client.putChunk(address, chunkId, data, sha256);
                return true;
            } catch (NodeException e) {
                LOG.warn("Попытка {} записи фрагмента {} на узел {} не удалась: {}", attempt, chunkId, address,
                        e.getMessage());
            }
        }
        return false;
    }

    private void rollback(Long fileId, List<Placed> placed) {
        for (Placed p : placed) {
            try {
                client.deleteChunk(p.address(), p.chunkId());
            } catch (NodeException e) {
                LOG.warn("Не удалось удалить фрагмент {} при откате: {}", p.chunkId(), e.getMessage());
            }
        }
        try {
            files.deleteById(fileId);
        } catch (RuntimeException e) {
            LOG.warn("Не удалось удалить запись файла {}: {}", fileId, e.getMessage());
        }
    }

    private FileEntry findOwned(long userId, long fileId) {
        return files.findByIdAndOwnerId(fileId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Файл не найден"));
    }

    private static FileResponse toResponse(FileEntry entry) {
        return new FileResponse(entry.getId(), entry.getName(), entry.getSizeBytes(),
                entry.getCreatedAt().toInstant(ZoneOffset.UTC));
    }

    private static String cleanName(String original) {
        String name = original == null ? "" : original.replace('\\', '_').replace('/', '_').trim();
        if (name.isEmpty()) {
            return "file";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }
}

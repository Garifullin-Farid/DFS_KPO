package ru.dfs.node;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.stream.Stream;

@Component
public class ChunkStore {

    private final Path dir;

    @Autowired
    public ChunkStore(NodeProperties props) {
        this(Path.of(props.dataDir()));
    }

    public ChunkStore(Path dir) {
        this.dir = dir;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void write(long id, byte[] data, String expectedSha256) throws IOException {
        if (!sha256(data).equalsIgnoreCase(expectedSha256)) {
            throw new IllegalArgumentException("Контрольная сумма фрагмента не совпадает");
        }
        Path target = file(id);
        Path temp = dir.resolve(id + ".tmp");
        Files.write(temp, data);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public Optional<byte[]> read(long id) throws IOException {
        Path path = file(id);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        return Optional.of(Files.readAllBytes(path));
    }

    public Optional<String> checksum(long id) throws IOException {
        return read(id).map(ChunkStore::sha256);
    }

    public boolean delete(long id) throws IOException {
        return Files.deleteIfExists(file(id));
    }

    public long count() throws IOException {
        try (Stream<Path> files = chunkFiles()) {
            return files.count();
        }
    }

    public long usedBytes() throws IOException {
        try (Stream<Path> files = chunkFiles()) {
            return files.mapToLong(p -> p.toFile().length()).sum();
        }
    }

    public long freeBytes() throws IOException {
        return Files.getFileStore(dir).getUsableSpace();
    }

    private Stream<Path> chunkFiles() throws IOException {
        return Files.list(dir).filter(p -> p.getFileName().toString().endsWith(".chunk"));
    }

    private Path file(long id) {
        return dir.resolve(id + ".chunk");
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 недоступен", e);
        }
    }
}

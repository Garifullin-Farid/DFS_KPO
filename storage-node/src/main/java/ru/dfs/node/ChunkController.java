package ru.dfs.node;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

@RestController
public class ChunkController {

    private final ChunkStore store;
    private final NodeProperties props;

    public ChunkController(ChunkStore store, NodeProperties props) {
        this.store = store;
        this.props = props;
    }

    @PutMapping(value = "/chunks/{id}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    public ResponseEntity<Void> put(@PathVariable long id,
                                    @RequestHeader("X-Chunk-Sha256") String sha256,
                                    @RequestBody byte[] data) throws IOException {
        try {
            store.write(id, data, sha256);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/chunks/{id}")
    public ResponseEntity<byte[]> get(@PathVariable long id) throws IOException {
        Optional<byte[]> data = store.read(id);
        if (data.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(data.get());
    }

    @GetMapping("/chunks/{id}/checksum")
    public ResponseEntity<String> checksum(@PathVariable long id) throws IOException {
        Optional<String> sum = store.checksum(id);
        if (sum.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(sum.get());
    }

    @DeleteMapping("/chunks/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) throws IOException {
        return store.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @GetMapping("/info")
    public Map<String, Object> info() throws IOException {
        return Map.of(
                "chunks", store.count(),
                "usedBytes", store.usedBytes(),
                "freeBytes", store.freeBytes(),
                "capacityBytes", props.capacityBytes());
    }
}

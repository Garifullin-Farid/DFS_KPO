package ru.dfs.node;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkStoreTest {

    @TempDir
    Path dir;

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void writtenChunkIsReadBack() throws IOException {
        ChunkStore store = new ChunkStore(dir);
        byte[] data = bytes("hello");

        store.write(1, data, ChunkStore.sha256(data));

        assertArrayEquals(data, store.read(1).orElseThrow());
        assertEquals(1, store.count());
        assertEquals(5, store.usedBytes());
    }

    @Test
    void chunkWithWrongChecksumIsRejected() throws IOException {
        ChunkStore store = new ChunkStore(dir);

        assertThrows(IllegalArgumentException.class, () -> store.write(1, bytes("hello"), "00"));

        assertTrue(store.read(1).isEmpty());
        assertEquals(0, store.count());
    }

    @Test
    void missingChunkIsEmpty() throws IOException {
        assertTrue(new ChunkStore(dir).read(42).isEmpty());
    }

    @Test
    void deleteRemovesChunk() throws IOException {
        ChunkStore store = new ChunkStore(dir);
        byte[] data = bytes("data");
        store.write(7, data, ChunkStore.sha256(data));

        assertTrue(store.delete(7));
        assertFalse(store.delete(7));
        assertTrue(store.read(7).isEmpty());
    }

    @Test
    void dataSurvivesNewStoreInstance() throws IOException {
        byte[] data = bytes("persist");
        new ChunkStore(dir).write(3, data, ChunkStore.sha256(data));

        assertArrayEquals(data, new ChunkStore(dir).read(3).orElseThrow());
    }

    @Test
    void knownChecksum() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ChunkStore.sha256(bytes("abc")));
    }

    @Test
    void checksumIsCalculatedFromStoredData() throws IOException {
        ChunkStore store = new ChunkStore(dir);
        byte[] data = bytes("abc");
        store.write(9, data, ChunkStore.sha256(data));

        assertEquals(ChunkStore.sha256(data), store.checksum(9).orElseThrow());
        assertTrue(store.checksum(10).isEmpty());
    }
}

package ru.dfs.coordinator.file;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ChunkReaderTest {

    private static List<byte[]> split(byte[] data, int chunkSize) throws IOException {
        ChunkReader reader = new ChunkReader(new ByteArrayInputStream(data), chunkSize);
        List<byte[]> parts = new ArrayList<>();
        byte[] part = reader.next();
        while (part != null) {
            parts.add(part);
            part = reader.next();
        }
        return parts;
    }

    private static byte[] sample(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < length; i++) {
            data[i] = (byte) i;
        }
        return data;
    }

    @Test
    void emptyInputGivesNoChunks() throws IOException {
        assertEquals(0, split(new byte[0], 4).size());
    }

    @Test
    void exactMultipleGivesEqualChunks() throws IOException {
        List<byte[]> parts = split(sample(8), 4);

        assertEquals(2, parts.size());
        assertEquals(4, parts.get(1).length);
    }

    @Test
    void lastChunkIsShorter() throws IOException {
        List<byte[]> parts = split(sample(10), 4);

        assertEquals(3, parts.size());
        assertEquals(2, parts.get(2).length);
    }

    @Test
    void inputSmallerThanChunkGivesOneChunk() throws IOException {
        List<byte[]> parts = split(sample(3), 4);

        assertEquals(1, parts.size());
        assertEquals(3, parts.get(0).length);
    }

    @Test
    void dataIsPreservedAfterSplit() throws IOException {
        byte[] original = sample(1000);
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        for (byte[] part : split(original, 64)) {
            joined.write(part);
        }

        assertArrayEquals(original, joined.toByteArray());
    }
}

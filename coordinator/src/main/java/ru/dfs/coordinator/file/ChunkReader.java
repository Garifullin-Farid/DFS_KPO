package ru.dfs.coordinator.file;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public class ChunkReader {

    private final InputStream in;
    private final int chunkSize;

    public ChunkReader(InputStream in, int chunkSize) {
        this.in = in;
        this.chunkSize = chunkSize;
    }

    public byte[] next() throws IOException {
        byte[] buffer = new byte[chunkSize];
        int read = in.readNBytes(buffer, 0, chunkSize);
        if (read == 0) {
            return null;
        }
        return read == chunkSize ? buffer : Arrays.copyOf(buffer, read);
    }
}

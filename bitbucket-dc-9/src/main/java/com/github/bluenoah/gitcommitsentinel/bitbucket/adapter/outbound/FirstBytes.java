package com.github.bluenoah.gitcommitsentinel.bitbucket.adapter.outbound;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

final class FirstBytes extends OutputStream {

    private final byte[] buffer;
    private int length;

    FirstBytes(int count) {
        this.buffer = new byte[count];
    }

    @Override
    public void write(int oneByte) throws IOException {
        write(new byte[] {(byte) oneByte}, 0, 1);
    }

    @Override
    public void write(byte[] bytes, int offset, int count) throws IOException {
        var kept = Math.min(count, buffer.length - length);
        System.arraycopy(bytes, offset, buffer, length, kept);
        length += kept;
        if (kept < count) {
            throw new IOException("the first %s bytes are enough".formatted(buffer.length));
        }
    }

    @Override
    public void close() {}

    boolean isFull() {
        return length == buffer.length;
    }

    byte[] bytes() {
        return Arrays.copyOf(buffer, length);
    }
}

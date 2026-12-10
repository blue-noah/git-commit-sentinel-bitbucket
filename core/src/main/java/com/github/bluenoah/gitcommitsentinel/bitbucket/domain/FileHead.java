package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.Arrays;
import java.util.stream.IntStream;

public final class FileHead {

    public static final int MAX_BYTES = 8000;

    private final byte[] bytes;

    private FileHead(byte[] bytes) {
        this.bytes = bytes;
    }

    public static FileHead of(byte[] firstBytes) {
        return new FileHead(Arrays.copyOf(firstBytes, Math.min(firstBytes.length, MAX_BYTES)));
    }

    public boolean isBinary() {
        return IntStream.range(0, bytes.length).anyMatch(index -> bytes[index] == 0);
    }

    public boolean isImage() {
        return startsWith(0, 0x89, 'P', 'N', 'G')
                || startsWith(0, 0xFF, 0xD8, 0xFF)
                || startsWith(0, 'G', 'I', 'F', '8')
                || startsWith(0, 'R', 'I', 'F', 'F') && startsWith(8, 'W', 'E', 'B', 'P')
                || startsWith(0, 0x00, 0x00, 0x01, 0x00)
                || startsWith(0, 'B', 'M');
    }

    private boolean startsWith(int offset, int... expectedBytes) {
        return bytes.length >= offset + expectedBytes.length
                && IntStream.range(0, expectedBytes.length)
                        .allMatch(index -> Byte.toUnsignedInt(bytes[offset + index]) == expectedBytes[index]);
    }
}

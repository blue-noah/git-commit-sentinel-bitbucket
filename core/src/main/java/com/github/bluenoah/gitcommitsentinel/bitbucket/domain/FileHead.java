package com.github.bluenoah.gitcommitsentinel.bitbucket.domain;

import java.util.stream.IntStream;

/**
 * What the first bytes of a file say about it: whether it is binary (a NUL byte among its first {@link #MAX_BYTES}),
 * and whether it is an image, by its signature. Only the answers are kept, not the bytes.
 */
public final class FileHead {

    public static final int MAX_BYTES = 8000;

    private final boolean binary;
    private final boolean image;

    private FileHead(byte[] firstBytes, int length) {
        this.binary = IntStream.range(0, length).anyMatch(index -> firstBytes[index] == 0);
        this.image = startsWithAnImageSignature(firstBytes, length);
    }

    public static FileHead of(byte[] firstBytes) {
        return new FileHead(firstBytes, Math.min(firstBytes.length, MAX_BYTES));
    }

    public boolean isBinary() {
        return binary;
    }

    public boolean isImage() {
        return image;
    }

    private boolean startsWithAnImageSignature(byte[] bytes, int length) {
        return startsWith(bytes, length, 0, 0x89, 'P', 'N', 'G')
                || startsWith(bytes, length, 0, 0xFF, 0xD8, 0xFF)
                || startsWith(bytes, length, 0, 'G', 'I', 'F', '8')
                || startsWith(bytes, length, 0, 'R', 'I', 'F', 'F') && startsWith(bytes, length, 8, 'W', 'E', 'B', 'P')
                || startsWith(bytes, length, 0, 0x00, 0x00, 0x01, 0x00)
                || startsWith(bytes, length, 0, 'B', 'M');
    }

    private boolean startsWith(byte[] bytes, int length, int offset, int... expectedBytes) {
        return length >= offset + expectedBytes.length
                && IntStream.range(0, expectedBytes.length)
                        .allMatch(index -> Byte.toUnsignedInt(bytes[offset + index]) == expectedBytes[index]);
    }
}

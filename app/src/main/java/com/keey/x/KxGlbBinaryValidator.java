package com.keey.x;

import java.io.IOException;

/** Bounded structural validator for binary glTF (GLB) version 2 files. */
public final class KxGlbBinaryValidator {
    public static final int DEFAULT_MAX_BYTES = 25 * 1024 * 1024;
    private static final long JSON_CHUNK = 0x4E4F534AL;
    private static final long BIN_CHUNK = 0x004E4942L;

    private KxGlbBinaryValidator() { }

    public static void validate(byte[] data) throws IOException {
        validate(data, DEFAULT_MAX_BYTES);
    }

    public static void validate(byte[] data, int maxBytes) throws IOException {
        if (data == null) throw new IOException("File GLB kosong");
        if (maxBytes < 20) throw new IllegalArgumentException("Batas ukuran GLB terlalu kecil");
        if (data.length > maxBytes) throw new IOException("File GLB melebihi batas ukuran");
        if (data.length < 20) throw new IOException("Header GLB terpotong");
        if (data[0] != 'g' || data[1] != 'l' || data[2] != 'T' || data[3] != 'F') {
            throw new IOException("Magic GLB tidak cocok");
        }

        long version = readU32Le(data, 4);
        if (version != 2L) throw new IOException("Hanya GLB versi 2 yang didukung");
        long declaredLength = readU32Le(data, 8);
        if (declaredLength != data.length) throw new IOException("Panjang GLB tidak cocok");

        int offset = 12;
        boolean firstChunk = true;
        boolean jsonSeen = false;
        boolean binSeen = false;
        int chunkCount = 0;
        while (offset < data.length) {
            if (offset > data.length - 8) throw new IOException("Header chunk GLB terpotong");
            long chunkLength = readU32Le(data, offset);
            long chunkType = readU32Le(data, offset + 4);
            if ((chunkLength & 3L) != 0L) throw new IOException("Panjang chunk GLB tidak sejajar 4 byte");
            long end = (long) offset + 8L + chunkLength;
            if (end > data.length) throw new IOException("Chunk GLB melewati batas file");
            if (firstChunk && chunkType != JSON_CHUNK) {
                throw new IOException("Chunk pertama GLB harus JSON");
            }
            if (chunkType == JSON_CHUNK) {
                if (jsonSeen || chunkLength == 0L) throw new IOException("Chunk JSON GLB duplikat/kosong");
                jsonSeen = true;
            } else if (chunkType == BIN_CHUNK) {
                if (binSeen) throw new IOException("Chunk BIN GLB duplikat");
                binSeen = true;
            }
            firstChunk = false;
            chunkCount++;
            offset = (int) end;
        }
        if (offset != data.length || !jsonSeen || chunkCount == 0) {
            throw new IOException("Struktur chunk GLB tidak lengkap");
        }
    }

    private static long readU32Le(byte[] data, int offset) throws IOException {
        if (offset < 0 || offset > data.length - 4) throw new IOException("Pembacaan header GLB di luar batas");
        return ((long) data[offset] & 0xffL)
                | (((long) data[offset + 1] & 0xffL) << 8)
                | (((long) data[offset + 2] & 0xffL) << 16)
                | (((long) data[offset + 3] & 0xffL) << 24);
    }
}

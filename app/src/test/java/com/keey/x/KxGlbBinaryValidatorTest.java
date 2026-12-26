package com.keey.x;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class KxGlbBinaryValidatorTest {
    private static final int JSON = 0x4E4F534A;
    private static final int BIN = 0x004E4942;

    private byte[] makeGlb(int version, boolean jsonFirst, boolean duplicateJson,
            int declaredDelta, boolean truncateChunk) throws Exception {
        byte[] json = new byte[]{'{', '}', ' ', ' '};
        byte[] bin = new byte[]{0, 0, 0, 0};
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        if (jsonFirst) writeChunk(chunks, JSON, json);
        else writeChunk(chunks, BIN, bin);
        if (duplicateJson) writeChunk(chunks, JSON, json);
        else if (jsonFirst) writeChunk(chunks, BIN, bin);
        else writeChunk(chunks, JSON, json);
        byte[] chunkBytes = chunks.toByteArray();
        int total = 12 + chunkBytes.length + declaredDelta;
        ByteBuffer header = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        header.put(new byte[]{'g', 'l', 'T', 'F'});
        header.putInt(version);
        header.putInt(total);
        byte[] result = new byte[12 + chunkBytes.length];
        System.arraycopy(header.array(), 0, result, 0, 12);
        System.arraycopy(chunkBytes, 0, result, 12, chunkBytes.length);
        if (truncateChunk) return java.util.Arrays.copyOf(result, result.length - 2);
        return result;
    }

    private void writeChunk(ByteArrayOutputStream out, int type, byte[] payload) throws Exception {
        ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(payload.length);
        header.putInt(type);
        out.write(header.array());
        out.write(payload);
    }

    @Test public void acceptsValidGlbV2JsonAndBinChunks() throws Exception {
        KxGlbBinaryValidator.validate(makeGlb(2, true, false, 0, false));
    }

    @Test public void rejectsWrongMagic() throws Exception {
        byte[] data = makeGlb(2, true, false, 0, false);
        data[0] = 'x';
        assertInvalid(data, 1024);
    }

    @Test public void rejectsUnsupportedVersion() throws Exception {
        assertInvalid(makeGlb(1, true, false, 0, false), 1024);
    }

    @Test public void rejectsDeclaredLengthMismatch() throws Exception {
        assertInvalid(makeGlb(2, true, false, 4, false), 1024);
    }

    @Test public void rejectsBinChunkBeforeJson() throws Exception {
        assertInvalid(makeGlb(2, false, false, 0, false), 1024);
    }

    @Test public void rejectsDuplicateJsonChunk() throws Exception {
        assertInvalid(makeGlb(2, true, true, 0, false), 1024);
    }

    @Test public void rejectsTruncatedChunkPayload() throws Exception {
        assertInvalid(makeGlb(2, true, false, 0, true), 1024);
    }

    @Test public void enforcesImportSizeBound() throws Exception {
        assertInvalid(makeGlb(2, true, false, 0, false), 20);
    }

    @Test public void rejectsNullAndShortInputs() {
        try {
            KxGlbBinaryValidator.validate(null, 1024);
            fail("null GLB must be rejected");
        } catch (IOException expected) { }
        assertInvalid(new byte[12], 1024);
    }

    private void assertInvalid(byte[] data, int maxBytes) {
        try {
            KxGlbBinaryValidator.validate(data, maxBytes);
            fail("Invalid GLB should be rejected");
        } catch (IOException expected) { }
    }
}

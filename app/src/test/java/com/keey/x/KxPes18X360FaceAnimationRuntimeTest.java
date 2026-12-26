package com.keey.x;

import org.junit.Test;
import java.io.IOException;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class KxPes18X360FaceAnimationRuntimeTest {
    private static byte[] packBits(int[][] fields) {
        List<Integer> bits = new ArrayList<>();
        for (int[] f : fields) for (int i=0;i<f[1];i++) bits.add((f[0] >>> i) & 1);
        byte[] out = new byte[((bits.size()+15)/16)*2];
        for (int start=0;start<bits.size();start+=16) {
            int word=0;
            for(int i=0;i<16 && start+i<bits.size();i++) word |= bits.get(start+i)<<i;
            out[(start/16)*2]=(byte)(word>>>8); out[(start/16)*2+1]=(byte)word;
        }
        return out;
    }
    private static int[][] key(int theta) {
        return new int[][]{{theta,12},{0,12},{0,12},{0,1},{0,1},{1,1}};
    }

    @Test public void readerUsesLsbBitsWithinBigEndianWords() throws Exception {
        KxPes18X360FaceAnimationRuntime.Word16BEBitReader r =
            new KxPes18X360FaceAnimationRuntime.Word16BEBitReader(packBits(new int[][]{{0x123,12},{0xA,4}}));
        assertEquals(0x123,r.read(12)); assertEquals(0xA,r.read(4));
    }
    @Test public void dynamicTrackEndsExactlyAtDeclaredFrameCountAndSlerps() throws Exception {
        int[][] a=key(151),b=key(23);
        int[][] all=new int[a.length+b.length*2+2][];
        int p=0; for(int[] f:a)all[p++]=f; all[p++]=new int[]{3,8};
        for(int[] f:b)all[p++]=f; all[p++]=new int[]{3,8}; for(int[] f:b)all[p++]=f;
        KxPes18X360FaceAnimationRuntime.Track t=KxPes18X360FaceAnimationRuntime.decodeQuaternionTrack(
            15,29,12,false,6,packBits(all));
        assertEquals(3,t.keyCount()); assertEquals(0,t.keyTick(0)); assertEquals(3,t.keyTick(1)); assertEquals(6,t.keyTick(2));
        for(int i=0;i<t.keyCount();i++)assertEquals(1f,t.key(i).norm(),1e-5f);
        assertEquals(1f,t.sample(1.5f).norm(),1e-5f);
    }
    @Test public void staticTrackReadsOnlyFirstKey() throws Exception {
        byte[] base=packBits(key(34)),padded=new byte[base.length+8];
        System.arraycopy(base,0,padded,0,base.length);
        for(int i=base.length;i<padded.length;i++)padded[i]=(byte)0xff;
        KxPes18X360FaceAnimationRuntime.Track t=KxPes18X360FaceAnimationRuntime.decodeQuaternionTrack(
            1,2,12,true,90,padded);
        assertEquals(1,t.keyCount()); assertTrue(t.isStatic); assertEquals(0,t.keyTick(0));
    }
    @Test public void zeroDeltaBeforeFrameCountIsRejected() {
        int[][] k=key(1),all=new int[k.length+1][];
        System.arraycopy(k,0,all,0,k.length); all[k.length]=new int[]{0,8};
        try { KxPes18X360FaceAnimationRuntime.decodeQuaternionTrack(1,2,12,false,8,packBits(all)); fail(); }
        catch(IOException expected){assertTrue(expected.getMessage().contains("Delta nol"));}
    }
    @Test public void keyBeyondFrameCountIsRejected() {
        int[][] k=key(1),all=new int[k.length+1+k.length][];
        System.arraycopy(k,0,all,0,k.length); all[k.length]=new int[]{9,8};
        System.arraycopy(k,0,all,k.length+1,k.length);
        try { KxPes18X360FaceAnimationRuntime.decodeQuaternionTrack(1,2,12,false,8,packBits(all)); fail(); }
        catch(IOException expected){assertTrue(expected.getMessage().contains("melewati frameCount"));}
    }
    private static void putInt(byte[] data, int offset, int value) {
        data[offset]=(byte)(value>>>24); data[offset+1]=(byte)(value>>>16);
        data[offset+2]=(byte)(value>>>8); data[offset+3]=(byte)value;
    }

    private static byte[] fixtureGani() {
        int[][] k0=key(151),k1=key(23);
        int[][] fields=new int[k0.length+k1.length*2+2][];
        int p=0; for(int[] f:k0)fields[p++]=f; fields[p++]=new int[]{3,8};
        for(int[] f:k1)fields[p++]=f; fields[p++]=new int[]{3,8}; for(int[] f:k1)fields[p++]=f;
        byte[] payload=packBits(fields);
        int dataStart=0xb0;
        byte[] gani=new byte[dataStart+payload.length];
        putInt(gani,0,0x0bfca2d2); putInt(gani,4,0x10); putInt(gani,8,gani.length);
        int motion=0x80;
        putInt(gani,motion,1); putInt(gani,motion+4,1); putInt(gani,motion+12,6);
        putInt(gani,motion+20,0x18);
        int group=motion+0x18;
        putInt(gani,group,0x12345678); gani[group+4]=1; gani[group+5]=0;
        int descriptor=group+8;
        putInt(gani,descriptor,16); gani[descriptor+4]=0; gani[descriptor+5]=2;
        gani[descriptor+6]=0; gani[descriptor+7]=12;
        System.arraycopy(payload,0,gani,dataStart,payload.length);
        return gani;
    }

    @Test public void parsesFullGaniHeaderGroupDescriptorAndPayload() throws Exception {
        KxPes18X360FaceAnimationRuntime.Clip clip =
            KxPes18X360FaceAnimationRuntime.parseClip(fixtureGani(), "fixture.gani");
        assertEquals(6,clip.frameCount);
        assertEquals("fixture.gani",clip.sourcePath);
        KxPes18X360FaceAnimationRuntime.Track track=clip.trackForUnit(0);
        assertNotNull(track);
        assertEquals(3,track.keyCount());
        assertEquals(6,track.keyTick(2));
        assertEquals(1f,track.sample(4.5f).norm(),1e-5f);
    }

    @Test public void indexesAndLoadsClipsDirectlyFromZipWithoutExtraction() throws Exception {
        File zipFile = File.createTempFile("keeyx-face-runtime-", ".zip");
        zipFile.deleteOnExit();
        String clipPath = "common/anime/FoxAnim/Face/Animations/Base/fixture.gani";
        try (ZipOutputStream zip = new ZipOutputStream(new java.io.FileOutputStream(zipFile))) {
            zip.putNextEntry(new ZipEntry(clipPath));
            zip.write(fixtureGani());
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("pes18-x360-face-animation-source-v1.json"));
            zip.write("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        List<String> paths = KxPes18X360FaceAnimationRuntime.listClipPaths(zipFile);
        assertEquals(1, paths.size());
        assertEquals(clipPath, paths.get(0));
        KxPes18X360FaceAnimationRuntime.Clip clip =
            KxPes18X360FaceAnimationRuntime.loadClip(zipFile, clipPath);
        assertEquals(6, clip.frameCount);
        assertEquals(3, clip.trackForUnit(0).keyCount());
        try {
            KxPes18X360FaceAnimationRuntime.loadClip(zipFile,
                "common/anime/FoxAnim/Face/Animations/Base/../../outside.gani");
            fail("path traversal must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Path klip"));
        }
    }

    @Test public void mapsBoneNamesThroughFrigUnitNotChannelIndex() {
        assertEquals(1,KxPes18X360FaceAnimationRuntime.unitForBone("skf_head"));
        assertEquals(2,KxPes18X360FaceAnimationRuntime.unitForBone("skf_jaw"));
        assertEquals(15,KxPes18X360FaceAnimationRuntime.unitForBone("skf_eyelid_t_r"));
        assertEquals(-1,KxPes18X360FaceAnimationRuntime.unitForBone("skf_lip_volume"));
    }
}

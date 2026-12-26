package com.keey.x;

import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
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
    @Test public void mapsBoneNamesThroughFrigUnitNotChannelIndex() {
        assertEquals(1,KxPes18X360FaceAnimationRuntime.unitForBone("skf_head"));
        assertEquals(2,KxPes18X360FaceAnimationRuntime.unitForBone("skf_jaw"));
        assertEquals(15,KxPes18X360FaceAnimationRuntime.unitForBone("skf_eyelid_t_r"));
        assertEquals(-1,KxPes18X360FaceAnimationRuntime.unitForBone("skf_lip_volume"));
    }
}

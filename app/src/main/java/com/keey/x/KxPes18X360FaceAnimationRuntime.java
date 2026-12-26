package com.keey.x;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Bounded reader for PES2018 X360 Face GANI quaternion tracks.
 * Vector tracks and renderer transform composition intentionally remain separate/gated.
 */
public final class KxPes18X360FaceAnimationRuntime {
    private static final int GANI_MAGIC = 0x0bfca2d2;
    private static final int MAX_CLIP_BYTES = 2 * 1024 * 1024;
    private static final String[] UNIT_BONES = {
            null, "skf_head", "skf_jaw", "skf_brow_o_l", "skf_brow_o_r",
            "skf_brow_i_l", "skf_brow_i_r", "skf_nasolabialfold_t_l",
            "skf_nasolabialfold_t_r", "skf_orbicularisoculi_b_r",
            "skf_orbicularisoculi_b_l", "skf_lip_b_l", "skf_lip_b_r",
            "skf_lip_b_c", "skf_glabella", "skf_eyelid_t_r", "skf_eyelid_t_l",
            "skf_eyelid_b_r", "skf_eyelid_b_l", "skf_nose", "skf_nosewing_l",
            "skf_nosewing_r", "skf_cheek_l", "skf_cheek_r", "skf_cheek_s_l",
            "skf_cheek_s_r", "skf_lip_t_l", "skf_lip_t_c", "skf_lip_t_r",
            "skf_lip_s_l", "skf_lip_s_r", "NMdriverB"
    };

    private KxPes18X360FaceAnimationRuntime() { }

    public static int unitForBone(String boneName) {
        if (boneName == null) return -1;
        for (int i = 0; i < UNIT_BONES.length; i++) if (boneName.equals(UNIT_BONES[i])) return i;
        return -1;
    }

    private static final String BASE_CLIPS = "common/anime/FoxAnim/Face/Animations/Base/";
    private static final String ADD_CLIPS = "common/anime/FoxAnim/Face/Animations/Add/";

    private static boolean isFaceClipPath(String path) {
        return path != null && !path.startsWith("/") && !path.contains("..")
                && path.endsWith(".gani")
                && (path.startsWith(BASE_CLIPS) || path.startsWith(ADD_CLIPS));
    }

    /** Returns all Face GANI paths in the compact ZIP without extracting the archive. */
    public static List<String> listClipPaths(File sourcePackZip) throws IOException {
        if (sourcePackZip == null || !sourcePackZip.isFile()) {
            throw new IOException("Paket animasi wajah belum tersedia.");
        }
        List<String> paths = new ArrayList<>();
        try (ZipFile zip = new ZipFile(sourcePackZip)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory() && isFaceClipPath(entry.getName())) {
                    paths.add(entry.getName());
                }
            }
        }
        Collections.sort(paths);
        return Collections.unmodifiableList(paths);
    }

    public static Clip loadClip(File sourcePackZip, String sourcePath) throws IOException {
        if (sourcePackZip == null || !sourcePackZip.isFile()) throw new IOException("Paket animasi wajah belum tersedia.");
        if (!isFaceClipPath(sourcePath)) throw new IOException("Path klip GANI tidak valid.");
        try (ZipFile zip = new ZipFile(sourcePackZip)) {
            ZipEntry entry = zip.getEntry(sourcePath);
            if (entry == null || entry.isDirectory()) throw new IOException("Klip tidak ditemukan: " + sourcePath);
            long size = entry.getSize();
            if (size <= 0 || size > MAX_CLIP_BYTES) throw new IOException("Ukuran klip GANI di luar batas.");
            try (InputStream in = zip.getInputStream(entry)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream((int) size);
                byte[] buffer = new byte[16 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (out.size() + n > MAX_CLIP_BYTES) throw new IOException("Klip GANI melebihi batas ukuran.");
                    out.write(buffer, 0, n);
                }
                if (out.size() != size) throw new IOException("Panjang klip GANI tidak cocok.");
                return parseClip(out.toByteArray(), sourcePath);
            }
        }
    }

    static Clip parseClip(byte[] data, String label) throws IOException {
        if (data == null || data.length < 0xa0) throw new IOException("Header GANI terpotong.");
        int magic = readU32(data, 0), nodeOffset = readU32(data, 4), declared = readU32(data, 8);
        if (magic != GANI_MAGIC) throw new IOException("Magic GANI X360 tidak cocok.");
        if (declared != data.length) throw new IOException("Ukuran GANI header/fisik berbeda.");
        if (nodeOffset < 0x10 || nodeOffset > data.length - 0x70 - 20) throw new IOException("Offset node GANI tidak valid.");
        int motion = nodeOffset + 0x70;
        int groupCount = readU32(data, motion), channelCount = readU32(data, motion + 4);
        int frameCount = readU32(data, motion + 12);
        if (groupCount <= 0 || groupCount > 4096 || channelCount <= 0 || channelCount > 65536
                || frameCount <= 0 || frameCount > 1_000_000) throw new IOException("Jumlah group/channel/frame tidak masuk akal.");
        int tableStart = motion + 20;
        long tableEndLong = (long) tableStart + (long) groupCount * 4L;
        if (tableEndLong > data.length) throw new IOException("Tabel offset group GANI terpotong.");
        int tableEnd = (int) tableEndLong;
        List<ChannelDescriptor> channels = new ArrayList<>(channelCount);
        Set<Integer> channelIds = new HashSet<>(), dataStarts = new HashSet<>();
        int total = 0;
        for (int group = 0; group < groupCount; group++) {
            long startLong = (long) motion + readU32(data, tableStart + group * 4);
            if (startLong < tableEnd || startLong > data.length - 8) throw new IOException("Offset group tidak valid: " + group);
            int start = (int) startLong;
            int segmentCount = data[start + 4] & 0xff, flags = data[start + 5] & 0xff;
            if ((flags & ~0x07) != 0) throw new IOException("Flag unit GANI tidak didukung.");
            long descEndLong = (long) start + 8L + (long) segmentCount * 8L;
            if (descEndLong > data.length) throw new IOException("Descriptor GANI terpotong.");
            int descEnd = (int) descEndLong;
            total += segmentCount;
            for (int segment = 0; segment < segmentCount; segment++) {
                int desc = start + 8 + segment * 8;
                int relative = readU32(data, desc), channelIndex = readI16(data, desc + 4);
                int typeFlags = data[desc + 6] & 0xff, bits = data[desc + 7] & 0xff;
                int nextOffset = typeFlags >>> 4, type = typeFlags & 0x0f;
                if (nextOffset != 0 && nextOffset != 8) throw new IOException("NextEntryOffset tidak didukung.");
                if (channelIndex < 0 || !channelIds.add(channelIndex)) throw new IOException("Indeks channel negatif/duplikat.");
                long dataStartLong = (long) desc + relative;
                if (dataStartLong < descEnd || dataStartLong >= data.length) throw new IOException("Offset payload channel tidak valid.");
                int dataStart = (int) dataStartLong;
                if (!dataStarts.add(dataStart)) throw new IOException("Offset payload channel duplikat.");
                channels.add(new ChannelDescriptor(group, channelIndex, flags, type, bits, dataStart));
            }
        }
        if (total != channelCount || channels.size() != channelCount) throw new IOException("Jumlah descriptor channel tidak cocok.");
        Collections.sort(channels, Comparator.comparingInt((ChannelDescriptor c) -> c.dataStart));
        Map<Integer, Track> tracks = new HashMap<>();
        for (int i = 0; i < channels.size(); i++) {
            ChannelDescriptor channel = channels.get(i);
            if (channel.type != 0 && channel.type != 5) continue;
            int end = i + 1 < channels.size() ? channels.get(i + 1).dataStart : data.length;
            if (end <= channel.dataStart) throw new IOException("Rentang payload quaternion kosong.");
            byte[] payload = new byte[end - channel.dataStart];
            System.arraycopy(data, channel.dataStart, payload, 0, payload.length);
            Track track = decodeQuaternionTrack(channel.group, channel.channelIndex, channel.bits,
                    (channel.unitFlags & 0x04) != 0, frameCount, payload);
            if (tracks.put(channel.group, track) != null) throw new IOException("Track quaternion unit duplikat.");
        }
        return new Clip(label, frameCount, tracks);
    }

    static Track decodeQuaternionTrack(int unit, int channel, int bits, boolean isStatic,
            int frameCount, byte[] payload) throws IOException {
        if (bits != 12 && bits != 20) throw new IOException("Lebar quaternion tidak didukung.");
        Word16BEBitReader reader = new Word16BEBitReader(payload);
        List<Integer> ticks = new ArrayList<>();
        List<Quaternion> values = new ArrayList<>();
        int tick = 0;
        readKey(reader, bits, tick, ticks, values);
        if (!isStatic) {
            int guard = 0;
            while (tick < frameCount) {
                int delta = reader.read(8);
                if (delta == 0) throw new IOException("Delta nol sebelum frameCount.");
                tick += delta;
                if (tick > frameCount) throw new IOException("Key quaternion melewati frameCount.");
                readKey(reader, bits, tick, ticks, values);
                if (++guard > frameCount + 1) throw new IOException("Jumlah key quaternion berlebihan.");
            }
            if (tick != frameCount) throw new IOException("Key terakhir tidak berakhir di frameCount.");
        }
        int[] frameTicks = new int[ticks.size()];
        Quaternion[] quats = new Quaternion[values.size()];
        for (int i = 0; i < ticks.size(); i++) { frameTicks[i] = ticks.get(i); quats[i] = values.get(i); }
        return new Track(unit, channel, frameCount, isStatic, frameTicks, quats);
    }

    private static void readKey(Word16BEBitReader reader, int bits, int tick,
            List<Integer> ticks, List<Quaternion> values) throws IOException {
        int theta = reader.read(bits), axisY = reader.read(bits), axisZ = reader.read(bits);
        int[] signs = {reader.read(1), reader.read(1), reader.read(1)};
        values.add(dequantize(theta, axisY, axisZ, signs, bits));
        ticks.add(tick);
    }

    static Quaternion dequantize(int theta, int axisY, int axisZ, int[] signs, int bits) throws IOException {
        double mask = (1L << bits) - 1L;
        double x = axisY / mask, y = axisZ / mask, z = (1.0 - x) - y;
        double length = Math.sqrt(x*x + y*y + z*z);
        if (!Double.isFinite(length) || length < 1e-12) throw new IOException("Sumbu quaternion degeneratif.");
        double halfAngle = (theta / mask) * (Math.PI * 0.5), scale = Math.sin(halfAngle) / length;
        Quaternion q = new Quaternion((float)(x*scale*(signs[0] == 0 ? 1 : -1)),
                (float)(y*scale*(signs[1] == 0 ? 1 : -1)),
                (float)(z*scale*(signs[2] == 0 ? 1 : -1)), (float)Math.cos(halfAngle));
        if (!Float.isFinite(q.x) || !Float.isFinite(q.y) || !Float.isFinite(q.z) || !Float.isFinite(q.w))
            throw new IOException("Quaternion menghasilkan nilai non-finite.");
        return q;
    }

    private static int readU32(byte[] data, int p) throws IOException {
        if (p < 0 || p > data.length - 4) throw new IOException("Pembacaan uint32 di luar GANI.");
        return ((data[p]&255)<<24)|((data[p+1]&255)<<16)|((data[p+2]&255)<<8)|(data[p+3]&255);
    }
    private static int readI16(byte[] data, int p) throws IOException {
        if (p < 0 || p > data.length - 2) throw new IOException("Pembacaan int16 di luar GANI.");
        return (short)(((data[p]&255)<<8)|(data[p+1]&255));
    }

    static final class ChannelDescriptor {
        final int group, channelIndex, unitFlags, type, bits, dataStart;
        ChannelDescriptor(int g,int c,int f,int t,int b,int d){group=g;channelIndex=c;unitFlags=f;type=t;bits=b;dataStart=d;}
    }
    static final class Word16BEBitReader {
        private final byte[] data; private int bit;
        Word16BEBitReader(byte[] d){data=d;}
        int read(int count) throws IOException {
            if (count < 0 || bit + count > data.length * 8L) throw new IOException("Bitstream Word16-BE terpotong.");
            int value=0;
            for(int i=0;i<count;i++){
                int offset=(bit>>>4)<<1;
                int word=((data[offset]&255)<<8)|(data[offset+1]&255);
                value|=((word >>> (bit&15))&1)<<i; bit++;
            }
            return value;
        }
    }
    public static final class Quaternion {
        public final float x,y,z,w;
        Quaternion(float x,float y,float z,float w){this.x=x;this.y=y;this.z=z;this.w=w;}
        public float norm(){return (float)Math.sqrt(x*x+y*y+z*z+w*w);}
        static Quaternion slerp(Quaternion a,Quaternion b,float t){
            float dot=a.x*b.x+a.y*b.y+a.z*b.z+a.w*b.w,bx=b.x,by=b.y,bz=b.z,bw=b.w;
            if(dot<0){dot=-dot;bx=-bx;by=-by;bz=-bz;bw=-bw;}
            dot=Math.max(-1f,Math.min(1f,dot));
            if(dot>0.9995f)return normalized(a.x+t*(bx-a.x),a.y+t*(by-a.y),a.z+t*(bz-a.z),a.w+t*(bw-a.w));
            double theta=Math.acos(dot),sin=Math.sin(theta);
            float u=(float)(Math.sin((1-t)*theta)/sin),v=(float)(Math.sin(t*theta)/sin);
            return normalized(u*a.x+v*bx,u*a.y+v*by,u*a.z+v*bz,u*a.w+v*bw);
        }
        private static Quaternion normalized(float x,float y,float z,float w){
            float n=(float)Math.sqrt(x*x+y*y+z*z+w*w);
            return n<1e-12f?new Quaternion(0,0,0,1):new Quaternion(x/n,y/n,z/n,w/n);
        }
    }
    public static final class Track {
        public final int unitIndex,channelIndex,frameCount; public final boolean isStatic;
        private final int[] ticks; private final Quaternion[] values;
        Track(int u,int c,int f,boolean s,int[] t,Quaternion[] v){unitIndex=u;channelIndex=c;frameCount=f;isStatic=s;ticks=t;values=v;}
        public int keyCount(){return values.length;}
        public int keyTick(int i){return ticks[i];}
        public Quaternion key(int i){return values[i];}
        public Quaternion sample(float frame){
            if(values.length==1||frame<=ticks[0])return values[0];
            int last=values.length-1;if(frame>=ticks[last])return values[last];
            int right=1;while(right<last&&frame>ticks[right])right++;
            int left=right-1;float span=Math.max(1f,ticks[right]-ticks[left]);
            return Quaternion.slerp(values[left],values[right],Math.max(0f,Math.min(1f,(frame-ticks[left])/span)));
        }
    }
    public static final class Clip {
        public final String sourcePath; public final int frameCount; private final Map<Integer,Track> tracks;
        Clip(String p,int f,Map<Integer,Track> t){sourcePath=p;frameCount=f;tracks=Collections.unmodifiableMap(new HashMap<>(t));}
        public Track trackForUnit(int unit){return tracks.get(unit);}
        public Track trackForBone(String name){int unit=unitForBone(name);return unit<0?null:trackForUnit(unit);}
        public Quaternion sampleBone(String name,float frame){Track t=trackForBone(name);return t==null?null:t.sample(frame);}
        public int quaternionTrackCount(){return tracks.size();}
    }
}

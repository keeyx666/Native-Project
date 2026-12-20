package com.keey.x;

/** Logika murni equalizer 5 pita (tanpa Android): preset, batas, dan pemetaan ke pita perangkat. */
public final class EqPresets {
    public static final int BANDS = 5;
    public static final int[] CENTER_HZ = {60, 230, 910, 3600, 14000};
    public static final String[] LABELS = {"60Hz", "230Hz", "910Hz", "3,6kHz", "14kHz"};
    public static final String[] NAMES = {"Datar", "Bass", "Vokal", "Treble", "Rock", "Pop", "Jazz", "Kustom"};
    public static final int CUSTOM = NAMES.length - 1;
    private static final int[][] DB = {
        {0,0,0,0,0}, {6,4,0,-1,-2}, {-2,0,4,3,-1}, {-2,-1,0,4,6},
        {5,3,-1,3,5}, {-1,2,4,2,-1}, {3,2,-2,2,4}
    };
    public static final int MAX_DB = 12;
    private EqPresets() { }
    public static int clampDb(int db) { return Math.max(-MAX_DB, Math.min(MAX_DB, db)); }
    public static int[] preset(int index) { return index < 0 || index >= DB.length ? new int[BANDS] : DB[index].clone(); }
    public static int match(int[] gains) {
        if (gains == null || gains.length != BANDS) return CUSTOM;
        for (int p=0;p<DB.length;p++) {
            boolean same=true;
            for (int b=0;b<BANDS;b++) if (DB[p][b] != gains[b]) { same=false; break; }
            if (same) return p;
        }
        return CUSTOM;
    }
    public static int nearestBand(int[] centers, int band) {
        int best=0; double bestD=Double.MAX_VALUE; double target=Math.log(CENTER_HZ[band]);
        for(int i=0;i<centers.length;i++){double d=Math.abs(Math.log(Math.max(1,centers[i]))-target);if(d<bestD){bestD=d;best=i;}}
        return best;
    }
    public static int[] toDevice(int[] centers, int[] gains) {
        int n=centers.length; int[] sum=new int[n],cnt=new int[n],out=new int[n];
        for(int b=0;b<BANDS;b++){int d=nearestBand(centers,b);sum[d]+=clampDb(gains[b]);cnt[d]++;}
        for(int i=0;i<n;i++)out[i]=cnt[i]==0?0:Math.round(sum[i]/(float)cnt[i]);
        return out;
    }
    public static String encode(int[] gains) {
        StringBuilder s=new StringBuilder();
        for(int i=0;i<BANDS;i++){if(i>0)s.append(',');s.append(clampDb(gains[i]));}
        return s.toString();
    }
    public static int[] decode(String value) {
        int[] gains=new int[BANDS]; if(value==null)return gains;
        String[] parts=value.split(",");
        for(int i=0;i<BANDS&&i<parts.length;i++)try{gains[i]=clampDb(Integer.parseInt(parts[i].trim()));}catch(NumberFormatException ignored){}
        return gains;
    }
}

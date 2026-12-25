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
    /**
     * Map the five authored EQ points onto every Android device band.
     * Interpolation is logarithmic in frequency (the way audio EQ bands are spaced),
     * so 10/13-band hardware equalizers do not leave half their bands stuck at 0 dB.
     */
    public static int[] toDevice(int[] centers, int[] gains) {
        if (centers == null || centers.length == 0) return new int[0];
        int[] out = new int[centers.length];
        for (int i = 0; i < centers.length; i++) {
            double target = Math.log(Math.max(1, centers[i]));
            int lower = -1, upper = -1;
            double lowerLog = -Double.MAX_VALUE, upperLog = Double.MAX_VALUE;
            for (int band = 0; band < BANDS; band++) {
                double point = Math.log(CENTER_HZ[band]);
                if (point <= target && point > lowerLog) {
                    lower = band;
                    lowerLog = point;
                }
                if (point >= target && point < upperLog) {
                    upper = band;
                    upperLog = point;
                }
            }
            int lowGain = clampDb(gains != null && gains.length > (lower < 0 ? 0 : lower)
                    ? gains[lower < 0 ? 0 : lower] : 0);
            int highGain = clampDb(gains != null && gains.length > (upper < 0 ? BANDS - 1 : upper)
                    ? gains[upper < 0 ? BANDS - 1 : upper] : 0);
            if (lower < 0) {
                out[i] = highGain;
            } else if (upper < 0 || lower == upper) {
                out[i] = lowGain;
            } else {
                double span = upperLog - lowerLog;
                double amount = span <= 0d ? 0d : (target - lowerLog) / span;
                out[i] = clampDb((int) Math.round(lowGain + (highGain - lowGain) * amount));
            }
        }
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

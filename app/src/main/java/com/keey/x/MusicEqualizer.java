package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;

/** Native Android 5-band equalizer attached to the active MediaPlayer audio session. */
public final class MusicEqualizer {
    private static final String PREF = "kx_eq";
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private LoudnessEnhancer loudnessEnhancer;
    private MusicEqualizer() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }
    public static boolean enabled(Context c) { return prefs(c).getBoolean("on", true); }
    public static int[] gains(Context c) { return EqPresets.decode(prefs(c).getString("gains", "3,2,0,1,2")); }
    public static int bass(Context c) { return Math.max(0, Math.min(1000, prefs(c).getInt("bass", 250))); }
    public static int presetIndex(Context c) { return EqPresets.match(gains(c)); }
    public static void setEnabled(Context c, boolean value) { prefs(c).edit().putBoolean("on", value).apply(); notifyService(c); }
    public static void setGains(Context c, int[] value) { if(value==null||value.length!=EqPresets.BANDS)return; prefs(c).edit().putString("gains", EqPresets.encode(value)).apply(); notifyService(c); }
    public static void setBass(Context c, int value) { prefs(c).edit().putInt("bass", Math.max(0,Math.min(1000,value))).apply(); notifyService(c); }
    private static void notifyService(Context c) {
        try { if (MusicPlaybackService.isRunning()) MusicPlaybackService.command(c, MusicPlaybackService.ACTION_EQ); }
        catch (RuntimeException ignored) { }
    }
    public static MusicEqualizer attach(Context c, int sessionId) {
        MusicEqualizer m=new MusicEqualizer();
        try { m.equalizer=new Equalizer(0,sessionId); } catch (RuntimeException ignored) { m.equalizer=null; }
        try { m.bassBoost=new BassBoost(0,sessionId); } catch (RuntimeException ignored) { m.bassBoost=null; }
        // Gentle, device-side loudness lift for quiet source files/streams. Kept independent
        // from the EQ On/Off switch so disabling tone shaping does not reduce playback level.
        try {
            m.loudnessEnhancer=new LoudnessEnhancer(sessionId);
            m.loudnessEnhancer.setTargetGain(350); // +3.5 dB; restrained to limit clipping risk
            m.loudnessEnhancer.setEnabled(true);
        } catch (RuntimeException ignored) {
            if (m.loudnessEnhancer != null) { try { m.loudnessEnhancer.release(); } catch (RuntimeException ignoredAgain) { } }
            m.loudnessEnhancer=null;
        }
        m.apply(c);
        return m;
    }
    public void apply(Context c) {
        boolean on=enabled(c);
        try {
            if(equalizer!=null) {
                short[] range=equalizer.getBandLevelRange();
                short count=equalizer.getNumberOfBands();
                int[] centers=new int[count];
                for(short i=0;i<count;i++)centers[i]=equalizer.getCenterFreq(i)/1000;
                int[] mapped=EqPresets.toDevice(centers,gains(c));
                for(short i=0;i<count;i++) {
                    int level=Math.max(range[0],Math.min(range[1],mapped[i]*100));
                    equalizer.setBandLevel(i,(short)level);
                }
                equalizer.setEnabled(on);
            }
        } catch (RuntimeException ignored) { }
        try {
            if(bassBoost!=null) {
                int strength=bass(c);
                if(bassBoost.getStrengthSupported())bassBoost.setStrength((short)strength);
                bassBoost.setEnabled(on&&strength>0);
            }
        } catch (RuntimeException ignored) { }
    }
    public void release() {
        try { if(equalizer!=null)equalizer.release(); } catch(RuntimeException ignored) { }
        try { if(bassBoost!=null)bassBoost.release(); } catch(RuntimeException ignored) { }
        equalizer=null; bassBoost=null;
        try { if(loudnessEnhancer!=null)loudnessEnhancer.release(); } catch(RuntimeException ignored) { }
        loudnessEnhancer=null;
    }
}

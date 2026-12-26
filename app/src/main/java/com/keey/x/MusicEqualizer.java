package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;

/** Native Android 5-band equalizer attached to the active MediaPlayer audio session. */
public final class MusicEqualizer {
    private static final String PREF = "kx_eq";
    private static final String TAG = "KeeyXEqualizer";
    // Higher AudioEffect priority helps this app obtain control when another app/effect
    // is also attached to the same output session.
    private static final int EFFECT_PRIORITY = 1000;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private LoudnessEnhancer loudnessEnhancer;
    private int sessionId = 0;
    private boolean equalizerControl;
    private boolean bassControl;
    private boolean loudnessControl;
    private boolean bluetoothSpeakerOutput;

    private MusicEqualizer() { }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
    public static boolean enabled(Context c) { return prefs(c).getBoolean("on", true); }
    /** A missing profile starts neutral; previously saved user gains are never overwritten. */
    public static int[] gains(Context c) {
        SharedPreferences p = prefs(c);
        String saved = p.getString("gains", null);
        return saved == null ? EqPresets.preset(0) : EqPresets.decode(saved);
    }
    /** Bass enhancement is opt-in. A hidden default boost can trigger Bluetooth DSP limiting. */
    public static int bass(Context c) { return Math.max(0, Math.min(1000, prefs(c).getInt("bass", 0))); }
    public static int presetIndex(Context c) { return EqPresets.match(gains(c)); }
    /** Runtime feedback from the active Android audio session; never infer hardware support from saved settings. */
    public static String status(Context c) {
        if (!MusicPlaybackService.isRunning())
            return "Menunggu musik diputar";
        return prefs(c).getString("runtime_status", "Menunggu musik diputar");
    }
    private void publishStatus(Context c, String value) {
        prefs(c).edit().putString("runtime_status", value).apply();
    }

    public static void setEnabled(Context c, boolean value) {
        prefs(c).edit().putBoolean("on", value).apply();
        notifyService(c);
    }
    public static void setGains(Context c, int[] value) {
        if (value == null || value.length != EqPresets.BANDS) return;
        prefs(c).edit().putString("gains", EqPresets.encode(value)).apply();
        notifyService(c);
    }
    public static void setBass(Context c, int value) {
        prefs(c).edit().putInt("bass", Math.max(0, Math.min(1000, value))).apply();
        notifyService(c);
    }
    private static void notifyService(Context c) {
        try {
            if (MusicPlaybackService.isRunning())
                MusicPlaybackService.command(c, MusicPlaybackService.ACTION_EQ);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to notify playback service", e);
        }
    }

    public static MusicEqualizer attach(Context c, int sessionId) {
        MusicEqualizer m = new MusicEqualizer();
        m.sessionId = sessionId;
        if (sessionId <= 0) {
            Log.w(TAG, "Invalid MediaPlayer audio session: " + sessionId);
            m.publishStatus(c, "Menunggu sesi audio");
            return m;
        }
        try {
            m.equalizer = new Equalizer(EFFECT_PRIORITY, sessionId);
            m.equalizerControl = m.equalizer.hasControl();
            Log.i(TAG, "Equalizer attached; control=" + m.equalizerControl
                    + ", bands=" + m.equalizer.getNumberOfBands());
        } catch (RuntimeException e) {
            Log.w(TAG, "Equalizer unavailable for session " + sessionId, e);
            m.releaseEqualizer();
        }
        try {
            m.bassBoost = new BassBoost(EFFECT_PRIORITY, sessionId);
            m.bassControl = m.bassBoost.hasControl();
            Log.i(TAG, "BassBoost attached; control=" + m.bassControl);
        } catch (RuntimeException e) {
            Log.w(TAG, "BassBoost unavailable for session " + sessionId, e);
            m.releaseBassBoost();
        }
        try {
            m.loudnessEnhancer = new LoudnessEnhancer(sessionId);
            m.loudnessControl = m.loudnessEnhancer.hasControl();
            Log.i(TAG, "LoudnessEnhancer attached; control=" + m.loudnessControl);
        } catch (RuntimeException e) {
            Log.w(TAG, "LoudnessEnhancer unavailable for session " + sessionId, e);
            m.releaseLoudnessEnhancer();
        }
        // Compensation is bounded and consistent across phone speakers, Bluetooth speakers,
        // TWS, and wired/Bluetooth headsets. The route flag remains API compatibility only.
        m.apply(c);
        return m;
    }

    public boolean isAvailable() {
        return equalizer != null && equalizerControl;
    }

    public int getSessionId() { return sessionId; }

    public void apply(Context c) {
        boolean on = enabled(c);
        boolean equalizerApplied = false;
        int outputBoostMb = AudioOutputDevicePolicy.equalizerMakeupGainMb(on, gains(c), bluetoothSpeakerOutput);

        // Apply only to this player's Android audio session, then read back the effect state.
        if (loudnessEnhancer != null) {
            try {
                if (!loudnessEnhancer.hasControl()) {
                    loudnessControl = false;
                    Log.w(TAG, "LoudnessEnhancer lost control for session " + sessionId);
                } else {
                    loudnessEnhancer.setTargetGain(outputBoostMb);
                    loudnessEnhancer.setEnabled(outputBoostMb > 0);
                    loudnessControl = Math.abs(loudnessEnhancer.getTargetGain() - outputBoostMb) <= 1f
                            && loudnessEnhancer.getEnabled() == (outputBoostMb > 0);
                    if (!loudnessControl) Log.w(TAG, "LoudnessEnhancer did not retain requested gain/state");
                }
            } catch (RuntimeException e) {
                loudnessControl = false;
                Log.w(TAG, "Failed applying EQ make-up gain to session " + sessionId, e);
            }
        }

        if (equalizer != null) {
            try {
                if (!equalizer.hasControl()) {
                    equalizerControl = false;
                    Log.w(TAG, "Equalizer lost control for session " + sessionId);
                } else {
                    equalizerControl = true;
                    short[] range = equalizer.getBandLevelRange();
                    short count = equalizer.getNumberOfBands();
                    int[] centers = new int[count];
                    for (short i = 0; i < count; i++)
                        centers[i] = equalizer.getCenterFreq(i) / 1000;
                    int[] mapped = EqPresets.toDevice(centers, gains(c));
                    boolean bandsRetained = true;
                    for (short i = 0; i < count; i++) {
                        int level = Math.max(range[0], Math.min(range[1], mapped[i] * 100));
                        equalizer.setBandLevel(i, (short) level);
                        if (equalizer.getBandLevel(i) != (short) level) bandsRetained = false;
                    }
                    equalizer.setEnabled(on);
                    equalizerApplied = bandsRetained && equalizer.getEnabled() == on;
                    if (!equalizerApplied)
                        Log.w(TAG, "Equalizer band/state read-back did not match requested profile");
                }
            } catch (RuntimeException e) {
                equalizerControl = false;
                equalizerApplied = false;
                Log.e(TAG, "Failed applying EQ to session " + sessionId, e);
            }
        }

        if (bassBoost != null) {
            try {
                if (!bassBoost.hasControl()) {
                    bassControl = false;
                    Log.w(TAG, "BassBoost lost control for session " + sessionId);
                } else {
                    int strength = bass(c);
                    boolean bassShouldBeEnabled = on && strength > 0;
                    if (bassBoost.getStrengthSupported()) bassBoost.setStrength((short) strength);
                    bassBoost.setEnabled(bassShouldBeEnabled);
                    bassControl = bassBoost.getEnabled() == bassShouldBeEnabled
                            && (!bassBoost.getStrengthSupported()
                            || bassBoost.getRoundedStrength() == (short) strength);
                    if (!bassControl) Log.w(TAG, "BassBoost did not retain requested strength/state");
                }
            } catch (RuntimeException e) {
                bassControl = false;
                Log.e(TAG, "Failed applying BassBoost to session " + sessionId, e);
            }
        }

        String runtimeStatus;
        if (equalizer == null) {
            runtimeStatus = "Equalizer tidak didukung perangkat";
        } else if (!equalizerControl) {
            runtimeStatus = "Efek audio tidak mendapat kontrol";
        } else if (!equalizerApplied) {
            runtimeStatus = "Equalizer gagal diterapkan";
        } else {
            runtimeStatus = on ? "Equalizer aktif" : "Equalizer nonaktif";
            if (on && bass(c) > 0 && bassBoost == null)
                runtimeStatus += " · Bass Boost tidak tersedia";
            else if (on && bass(c) > 0 && !bassControl)
                runtimeStatus += " · Bass Boost gagal diterapkan";
        }
        if (outputBoostMb > 0) {
            runtimeStatus += loudnessControl ? " · EQ loudness +"
                    + (outputBoostMb / 100f) + " dB"
                    : " · EQ loudness: efek gain tidak didukung";
        }
        publishStatus(c, runtimeStatus);
    }

    /** Update the output profile when Android routes the active MediaPlayer to another device. */
    public void setBluetoothSpeakerOutput(Context c, boolean active) {
        if (bluetoothSpeakerOutput == active) return;
        bluetoothSpeakerOutput = active;
        apply(c);
    }

    private void releaseEqualizer() {
        if (equalizer != null) {
            try { equalizer.release(); } catch (RuntimeException ignored) { }
            equalizer = null;
        }
        equalizerControl = false;
    }
    private void releaseBassBoost() {
        if (bassBoost != null) {
            try { bassBoost.release(); } catch (RuntimeException ignored) { }
            bassBoost = null;
        }
        bassControl = false;
    }
    public void release(Context c) {
        release();
        publishStatus(c, "Menunggu musik diputar");
    }

    private void releaseLoudnessEnhancer() {
        if (loudnessEnhancer != null) {
            try { loudnessEnhancer.release(); } catch (RuntimeException ignored) { }
            loudnessEnhancer = null;
        }
        loudnessControl = false;
    }

    public void release() {
        releaseEqualizer();
        releaseBassBoost();
        releaseLoudnessEnhancer();
        bluetoothSpeakerOutput = false;
    }
}

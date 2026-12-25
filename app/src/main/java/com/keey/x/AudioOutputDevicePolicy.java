package com.keey.x;

/**
 * Output-device classification and EQ headroom compensation.
 *
 * Compensation follows the user's positive EQ peak and is capped at +3 dB.
 * A flat curve receives no extra gain, avoiding a fixed loudness jump on every new track.
 * The same rule is used for phone speakers, BT speakers, battery speakers, TWS and headsets.
 */
public final class AudioOutputDevicePolicy {
    private static final int MAX_EQ_MAKEUP_GAIN_MB = 300; // +3 dB safety ceiling.
    private AudioOutputDevicePolicy() { }

    public static String classifyBluetooth(String name, boolean bleSpeaker, boolean bleHeadset,
                                           boolean classSpeaker, boolean classHeadset,
                                           boolean scoRoute) {
        if (isSalonSpeakerName(name)) return "bt_salon";
        if (bleSpeaker || classSpeaker || isSpeakerName(name)) return "bt_speaker";
        if (isTwsName(name)) return "bt_tws";
        if (bleHeadset || classHeadset || scoRoute) return "bt_headset";
        return "bt";
    }

    public static boolean isBluetoothType(String type) {
        return "bt".equals(type) || "bt_speaker".equals(type) || "bt_salon".equals(type)
                || "bt_headset".equals(type) || "bt_tws".equals(type);
    }

    public static boolean isBluetoothSpeakerType(String type) {
        return "bt_speaker".equals(type) || "bt_salon".equals(type);
    }

    /** A level is displayable only when it came from the audio peripheral, not a placeholder. */
    public static boolean hasBatteryLevel(int level) {
        return level >= 0 && level <= 100;
    }

    /**
     * Compensate only the headroom consumed by positive EQ bands. The route argument is
     * retained for compatibility; the same compensation applies to every output device.
     * Flat/negative curves get no synthetic gain, preventing tracks from jumping louder.
     */
    public static int equalizerMakeupGainMb(boolean equalizerEnabled, int[] gainsDb,
                                            boolean bluetoothSpeakerRoute) {
        if (!equalizerEnabled || gainsDb == null || gainsDb.length == 0) return 0;
        int peakPositiveDb = 0;
        for (int gain : gainsDb) peakPositiveDb = Math.max(peakPositiveDb, Math.max(0, gain));
        return Math.min(MAX_EQ_MAKEUP_GAIN_MB, peakPositiveDb * 50);
    }

    /** Legacy route-only helper intentionally returns no fixed boost without an EQ curve. */
    @Deprecated
    public static int bluetoothSpeakerGainMb(boolean equalizerEnabled, boolean bluetoothSpeakerRoute) {
        return 0;
    }

    private static String normalized(String name) {
        return name == null ? "" : name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ').trim();
    }

    private static boolean isSalonSpeakerName(String name) {
        String n = normalized(name);
        return n.contains("salon") || n.contains("speaker aktif") || n.contains("sound system")
                || n.contains("pa system") || n.contains("portable pa") || n.contains("loudspeaker")
                || n.contains("partybox") || n.contains("karaoke") || n.contains("trolley speaker")
                || n.contains("tower speaker") || n.contains("sound tower") || n.contains("subwoofer")
                || n.contains("woofer") || n.contains("jbl party") || n.contains("sony srs xp");
    }

    private static boolean isSpeakerName(String name) {
        String n = normalized(name);
        return n.contains("speaker") || n.contains("soundbar") || n.contains("boombox")
                || n.contains("jbl flip") || n.contains("jbl charge") || n.contains("jbl go")
                || n.contains("sony srs") || n.contains("marshall emberton")
                || n.contains("ue boom") || n.contains("ultimate ears")
                || n.contains("soundcore motion") || n.contains("stormbox")
                // The Kisoni/Kisonli Q40 Mini identifies itself without the word "speaker"
                // on some Android builds, although it is used as a portable loudspeaker.
                || n.contains("kisoni q40") || n.contains("kisonli q40");
    }

    private static boolean isTwsName(String name) {
        String n = normalized(name);
        return n.contains("tws") || n.contains("earbud") || n.contains("earbuds")
                || n.contains("airpods") || n.contains("buds") || n.contains("freebuds")
                || n.contains("soundcore liberty") || n.contains("jabra elite")
                || n.contains("wf 1000");
    }
}

package com.keey.x;

/** Pure output-device classification and bounded EQ loudness compensation rules. */
public final class AudioOutputDevicePolicy {
    private static final int EQ_MAKEUP_GAIN_MB = 600; // +6 dB ceiling for every output route.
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

    /**
     * Bounded EQ loudness make-up applied consistently to every route: phone speaker,
     * Bluetooth speakers, battery-powered speakers, TWS, and wired/Bluetooth headsets.
     * The route argument remains for API compatibility; it no longer changes the ceiling.
     */
    public static int equalizerMakeupGainMb(boolean equalizerEnabled, int[] gainsDb,
                                            boolean bluetoothSpeakerRoute) {
        if (!equalizerEnabled || gainsDb == null || gainsDb.length == 0) return 0;
        // Only negative EQ bands create attenuation that may need make-up gain.
        // Positive boosts must never be counted as "lost loudness": doing so adds
        // unnecessary gain on already-hot curves and increases clipping risk.
        int cutSumDb = 0;
        for (int gain : gainsDb) {
            int bounded = Math.max(-12, Math.min(12, gain));
            cutSumDb += Math.max(0, -bounded);
        }
        int averageCutDb = Math.round(cutSumDb / (float) gainsDb.length);
        return Math.max(0, Math.min(EQ_MAKEUP_GAIN_MB, averageCutDb * 100));
    }

    /** Backward-compatible route helper retained for existing policy callers/tests. */
    public static int bluetoothSpeakerGainMb(boolean equalizerEnabled, boolean bluetoothSpeakerRoute) {
        return equalizerEnabled && bluetoothSpeakerRoute ? EQ_MAKEUP_GAIN_MB : 0;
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

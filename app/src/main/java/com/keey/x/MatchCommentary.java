package com.keey.x;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

/** Native match-event commentary. Speech is driven by match events, never by a wall-clock timer. */
public final class MatchCommentary implements TextToSpeech.OnInitListener {
    public static final String INDONESIAN = "id";
    public static final String ENGLISH = "en";
    private static final String PREFS = "keeyx_match_commentary";
    private final Context appContext;
    private TextToSpeech tts;
    private String language = INDONESIAN;
    private boolean ready, enabled = true, released;
    private float volume = 0.85f;

    public MatchCommentary(Context context) {
        appContext = context.getApplicationContext();
        android.content.SharedPreferences prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        language = prefs.getString("language", INDONESIAN);
        if (!ENGLISH.equals(language)) language = INDONESIAN;
        enabled = prefs.getBoolean("enabled", true);
        volume = Math.max(0f, Math.min(1f, prefs.getFloat("volume", 0.85f)));
        tts = new TextToSpeech(appContext, this);
    }

    @Override public void onInit(int status) {
        if (released || tts == null) return;
        ready = status == TextToSpeech.SUCCESS && applyLocale();
    }

    private boolean applyLocale() {
        if (tts == null) return false;
        Locale locale = INDONESIAN.equals(language) ? new Locale("id", "ID") : Locale.UK;
        int result = tts.setLanguage(locale);
        return result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED;
    }

    public void setLanguage(String value) {
        language = ENGLISH.equalsIgnoreCase(value) ? ENGLISH : INDONESIAN;
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("language", language).apply();
        if (ready && tts != null) ready = applyLocale();
    }

    public String getLanguage() { return language; }
    public void setEnabled(boolean value) {
        enabled = value;
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled", value).apply();
        if (!value) stop();
    }
    public boolean isEnabled() { return enabled; }
    public void setVolume(float value) {
        volume = Math.max(0f, Math.min(1f, value));
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("volume", volume).apply();
    }

    public static int getVolumePercent(Context context) {
        float value = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("volume", 0.85f);
        return Math.round(Math.max(0f, Math.min(1f, value)) * 100f);
    }

    public static void setVolumePercent(Context context, int percent) {
        float value = Math.max(0, Math.min(100, percent)) / 100f;
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putFloat("volume", value).apply();
    }

    public void goal(boolean ownTeam, String scorer) {
        String name = safeName(scorer);
        say(INDONESIAN.equals(language)
                ? (ownTeam ? "Gooool! " : "Gol untuk lawan. ") + name + "!"
                : (ownTeam ? "What a goal! " : "The opponents score. ") + name + "!");
    }

    public void substitution(String playerIn) {
        say(INDONESIAN.equals(language) ? "Pergantian pemain. " + safeName(playerIn) + " masuk."
                : "A substitution. " + safeName(playerIn) + " comes on.");
    }

    public void halfTime() {
        say(INDONESIAN.equals(language) ? "Peluit akhir babak pertama." : "That is half time.");
    }

    public void fullTime() {
        say(INDONESIAN.equals(language) ? "Pertandingan selesai." : "That is full time.");
    }

    public void chance() {
        say(INDONESIAN.equals(language) ? "Peluang berbahaya!" : "A dangerous chance!");
    }

    public void say(String text) {
        if (!enabled || !ready || released || tts == null || text == null || text.trim().isEmpty()) return;
        // Read the shared preference for every utterance so the Settings slider
        // takes effect immediately, including while this TTS instance is alive.
        volume = Math.max(0f, Math.min(1f, appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getFloat("volume", volume)));
        Bundle params = new Bundle();
        params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "kx-match-" + System.nanoTime());
    }

    public void stop() { if (tts != null) tts.stop(); }

    public void release() {
        released = true;
        ready = false;
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
    }

    private static String safeName(String value) {
        return value == null || value.trim().isEmpty() ? "" : value.trim();
    }
}

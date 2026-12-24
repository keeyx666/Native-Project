package com.keey.x;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** App-locale foundation using BCP-47 language tags and the device's ICU/Android locale inventory. */
public final class KeeyXLocale {
    private static final String PREFS = "keeyx_prefs";
    private static final String KEY = "app_language_tag";
    private KeeyXLocale() {}

    /** KeeyX currently ships exactly two application languages: Indonesian and English. */
    static String normalizeTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) return "id";
        String language = Locale.forLanguageTag(tag.trim()).getLanguage();
        if ("en".equalsIgnoreCase(language)) return "en";
        if ("id".equalsIgnoreCase(language) || "in".equalsIgnoreCase(language)) return "id";
        // Unsupported legacy selections safely fall back to the product's default language.
        return "id";
    }

    public static String getTag(Context context) {
        String stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "id");
        return normalizeTag(stored);
    }

    public static void setTag(Context context, String tag) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, normalizeTag(tag)).apply();
    }

    public static Context wrap(Context base) {
        Locale locale = Locale.forLanguageTag(getTag(base));
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    /** Only the two supported app language tags are offered; Android system locales are not exposed. */
    public static String[] availableTags() {
        return new String[]{"id", "en"};
    }

    public static String displayName(String tag) {
        return "en".equals(normalizeTag(tag)) ? "English" : "Bahasa Indonesia";
    }
}

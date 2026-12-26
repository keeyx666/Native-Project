package com.keey.x;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import java.util.Locale;

/** KeeyX app-locale policy: Indonesian and English are supported; other tags fall back to English. */
public final class KeeyXLocale {
    private static final String PREFS = "keeyx_prefs";
    private static final String KEY = "app_language_tag";
    static final String SYSTEM = "system";
    private KeeyXLocale() {}

    /** KeeyX currently ships exactly two application languages: Indonesian and English. */
    static String normalizeTag(String tag) {
        if (tag == null || tag.trim().isEmpty()) return "en";
        String language = Locale.forLanguageTag(tag.trim()).getLanguage();
        if ("en".equalsIgnoreCase(language)) return "en";
        if ("id".equalsIgnoreCase(language) || "in".equalsIgnoreCase(language)) return "id";
        return "en";
    }

    static boolean validServerChoice(String tag) {
        return SYSTEM.equals(tag) || "en".equals(tag) || "id".equals(tag);
    }

    static String preference(String tag) {
        return tag == null || tag.trim().isEmpty() || SYSTEM.equalsIgnoreCase(tag.trim())
                ? SYSTEM : normalizeTag(tag);
    }

    static String resolve(String selection, String deviceTag) {
        String choice = preference(selection);
        return SYSTEM.equals(choice) ? normalizeTag(deviceTag) : choice;
    }

    public static String selected(Context context) {
        return preference(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, SYSTEM));
    }

    public static String getTag(Context context) {
        // The wrapped context and Locale.getDefault() may still contain a previous override.
        android.os.LocaleList locales = Resources.getSystem().getConfiguration().getLocales();
        return resolve(selected(context), locales.isEmpty() ? null : locales.get(0).toLanguageTag());
    }

    public static void setTag(Context context, String tag) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, preference(tag)).apply();
    }

    public static Context wrap(Context base) {
        Locale locale = Locale.forLanguageTag(getTag(base));
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    /** Persist the choice independently of the current device language. */
    public static String[] availableTags() {
        return new String[]{SYSTEM, "id", "en"};
    }

    public static String displayName(Context context, String tag) {
        return SYSTEM.equals(tag) ? context.getString(R.string.language_system) : displayName(tag);
    }

    static String displayName(String tag) {
        return "en".equals(normalizeTag(tag)) ? "English" : "Bahasa Indonesia";
    }
}

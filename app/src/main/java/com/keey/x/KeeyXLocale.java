package com.keey.x;

import android.content.Context;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import java.util.Locale;
import java.util.TreeMap;
import java.util.Map;

/** App-locale foundation using BCP-47 language tags and the device's ICU/Android locale inventory. */
public final class KeeyXLocale {
    private static final String PREFS = "keeyx_prefs";
    private static final String KEY = "app_language_tag";
    private KeeyXLocale() {}

    public static String getTag(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "");
    }

    public static void setTag(Context context, String tag) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag == null ? "" : tag).apply();
    }

    public static Context wrap(Context base) {
        String tag = getTag(base);
        if (tag == null || tag.isEmpty()) return base;
        Locale locale = Locale.forLanguageTag(tag);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    /** Distinct language-region variants installed in the platform locale database. */
    public static String[] availableTags() {
        TreeMap<String, String> options = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Locale locale : Locale.getAvailableLocales()) {
            String language = locale.getLanguage();
            if (language == null || language.isEmpty() || "und".equals(language)) continue;
            String tag = locale.toLanguageTag();
            if (tag == null || tag.isEmpty() || "und".equals(tag)) continue;
            // Show both internationally recognizable English and native-language names.
            String nativeName = locale.getDisplayName(locale);
            String englishName = locale.getDisplayName(Locale.ENGLISH);
            if (nativeName == null || nativeName.trim().isEmpty()) nativeName = tag;
            if (englishName == null || englishName.trim().isEmpty()) englishName = tag;
            options.put(englishName + "  —  " + nativeName + "  ·  " + tag, tag);
        }
        String[] result = options.values().toArray(new String[0]);
        // Keep Indonesian variants at the top for the KeeyX default audience.
        java.util.Arrays.sort(result, (left, right) -> {
            boolean leftId = "id".equals(Lang.normalize(Locale.forLanguageTag(left).getLanguage()));
            boolean rightId = "id".equals(Lang.normalize(Locale.forLanguageTag(right).getLanguage()));
            if (leftId != rightId) return leftId ? -1 : 1;
            return left.compareToIgnoreCase(right);
        });
        return result;
    }

    public static String displayName(String tag) {
        if (tag == null || tag.isEmpty()) return "System default";
        Locale locale = Locale.forLanguageTag(tag);
        return locale.getDisplayName(Locale.ENGLISH) + "  —  " + locale.getDisplayName(locale) + "  ·  " + tag;
    }
}

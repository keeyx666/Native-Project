package com.keey.x;

import android.content.Context;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Centralized in-app haptics preference. Defaults to enabled for existing users. */
public final class KxHaptics {
    private static final String PREFS = "keeyx_prefs";
    private static final String KEY_ENABLED = "haptics_enabled";
    private KxHaptics() {}

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static boolean tick(View view) {
        if (view == null || !isEnabled(view.getContext())) return false;
        return view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }
}

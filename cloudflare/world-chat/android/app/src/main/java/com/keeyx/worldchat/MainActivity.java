package com.keeyx.worldchat;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.browser.customtabs.CustomTabsIntent;

/**
 * Lightweight Android entry point for KeeyX World Chat.
 *
 * The production chat remains hosted on Cloudflare Pages. Opening it in a
 * browser-provided Custom Tab keeps Google Identity Services in a supported
 * browser context instead of embedding Google's sign-in flow in a WebView.
 */
public final class MainActivity extends Activity {
    private static final String WORLD_CHAT_URL =
            "https://keeyx-world-chat.pages.dev/";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(Color.rgb(8, 13, 12));
        getWindow().setNavigationBarColor(Color.rgb(8, 13, 12));

        openWorldChat();
    }

    private void openWorldChat() {
        Uri uri = Uri.parse(WORLD_CHAT_URL);

        try {
            CustomTabsIntent customTabs = new CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setUrlBarHidingEnabled(true)
                    .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
                    .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                    .build();

            customTabs.launchUrl(this, uri);
            finish();
        } catch (ActivityNotFoundException | IllegalStateException error) {
            try {
                Intent browser = new Intent(Intent.ACTION_VIEW, uri);
                startActivity(browser);
                finish();
            } catch (ActivityNotFoundException noBrowser) {
                Toast.makeText(
                        this,
                        "Browser tidak ditemukan. Pasang atau aktifkan Chrome terlebih dahulu.",
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }
}

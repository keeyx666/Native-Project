package com.keey.x;

import android.app.Activity;
import android.os.Bundle;
import android.net.Uri;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.filament.Engine;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.utils.ModelViewer;
import com.google.android.filament.utils.Float3;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * Native Filament GLB smoke-test viewer.
 * The bundled asset is a static arm reference only, never a player identity/model.
 */
public final class KxGlbViewerActivity extends Activity implements Choreographer.FrameCallback {
    public static final String EXTRA_ASSET = "kx_glb_asset";
    public static final String EXTRA_URI = "kx_glb_uri";
    private static final String DEFAULT_ASSET = "players/preflight_arm_reference.glb";

    private SurfaceView surfaceView;
    private ModelViewer modelViewer;
    private boolean framePosted;
    private boolean destroyed;
    private long nextRenderNanos;
    private long renderIntervalNanos;
    private int cadenceSamples;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        KxUi ui = new KxUi(this, KxUi.lastColors(this));
        KxDesignSystem design = ui.design();
        FrameLayout root = new FrameLayout(this);
        root.setBackground(ui.pageBackground());
        surfaceView = new SurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(-1, -1));

        status = design.text("", 13, ui.TEXT, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(24), dp(12), dp(24), dp(12));
        status.setBackground(design.surface(KxUi.alpha(ui.PANEL, 0.92f), 0, ui.LINE));
        status.setOnApplyWindowInsetsListener((view, insets) -> {
            int safeTop = 0;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                safeTop = insets.getInsets(android.view.WindowInsets.Type.displayCutout()).top;
            } else if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                safeTop = insets.getDisplayCutout().getSafeInsetTop();
            }
            view.setPadding(dp(24), dp(12) + safeTop, dp(24), dp(12));
            return insets;
        });
        status.setText("Memuat model uji GLB…");
        FrameLayout.LayoutParams label = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(status, label);
        setContentView(root);
        root.post(root::requestApplyInsets);

        try {
            // Filament 1.56.0 exposes the four-argument Java constructor.
            modelViewer = new ModelViewer(surfaceView, Engine.create(),
                    new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
            surfaceView.setOnTouchListener(modelViewer);

            String sourceUri = getIntent().getStringExtra(EXTRA_URI);
            byte[] bytes;
            if (sourceUri != null && !sourceUri.trim().isEmpty()) {
                bytes = readDocument(Uri.parse(sourceUri));
                status.setText("Preview GLB lokal • aset diagnostik, bukan model pemain pertandingan");
            } else {
                String asset = getIntent().getStringExtra(EXTRA_ASSET);
                if (asset == null || asset.trim().isEmpty()) asset = DEFAULT_ASSET;
                bytes = readAsset(asset);
                status.setText("Model uji GLB bawaan • bukan model pemain");
            }
            if (bytes.length < 20 || bytes.length > 128 * 1024 * 1024) {
                throw new IOException("Ukuran GLB tidak valid atau melewati batas 128 MB");
            }
            modelViewer.loadModelGlb(ByteBuffer.wrap(bytes));
            modelViewer.transformToUnitCube(new Float3(0.0f, 0.0f, -4.0f));
        } catch (Exception error) {
            status.setText("Model GLB belum dapat dimuat");
            Toast.makeText(this, "Preview GLB gagal: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private byte[] readDocument(Uri uri) throws IOException {
        if (uri == null) throw new IOException("Lokasi GLB tidak tersedia");
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("GLB tidak dapat dibuka");
            byte[] chunk = new byte[16 * 1024];
            int count;
            int total = 0;
            while ((count = in.read(chunk)) != -1) {
                total += count;
                if (total > 128 * 1024 * 1024) throw new IOException("GLB melewati batas 128 MB");
                out.write(chunk, 0, count);
            }
            return out.toByteArray();
        }
    }

    private byte[] readAsset(String path) throws IOException {
        try (InputStream in = getAssets().open(path);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[16 * 1024];
            int count;
            while ((count = in.read(chunk)) != -1) out.write(chunk, 0, count);
            return out.toByteArray();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (modelViewer != null && !destroyed && !framePosted) {
            refreshRenderCadence();
            nextRenderNanos = 0L;
            cadenceSamples = 0;
            framePosted = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    /** Re-evaluate after each sample window so Android refresh-mode changes are respected. */
    private void refreshRenderCadence() {
        float targetFps = KxPerf.targetFrameRate(this, true);
        renderIntervalNanos = Math.max(1L, (long) (1_000_000_000d / targetFps));
    }

    @Override public void doFrame(long frameTimeNanos) {
        framePosted = false;
        if (destroyed || isFinishing() || modelViewer == null) return;

        if (nextRenderNanos == 0L || frameTimeNanos >= nextRenderNanos) {
            modelViewer.render(frameTimeNanos);
            nextRenderNanos = frameTimeNanos + renderIntervalNanos;
        }

        if (++cadenceSamples >= 120) {
            cadenceSamples = 0;
            refreshRenderCadence();
        }
        framePosted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override protected void onPause() {
        if (framePosted) {
            Choreographer.getInstance().removeFrameCallback(this);
            framePosted = false;
        }
        nextRenderNanos = 0L;
        super.onPause();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (framePosted) Choreographer.getInstance().removeFrameCallback(this);
        framePosted = false;
        nextRenderNanos = 0L;
        renderIntervalNanos = 0L;
        // ModelViewer 1.56.0 owns and tears down its engine when its SurfaceView detaches.
        // Do not call a nonexistent Java destroy() method or destroy the engine twice.
        modelViewer = null;
        surfaceView = null;
        super.onDestroy();
    }
}

package com.keey.x;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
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
    public static final String EXTRA_DOCUMENT_URI = "kx_glb_document_uri";
    public static final String EXTRA_LABEL = "kx_glb_label";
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

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(8, 12, 22));
        surfaceView = new SurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(-1, -1));

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(13);
        status.setGravity(Gravity.CENTER);
        status.setPadding(24, 12, 24, 12);
        status.setBackgroundColor(0x99080C16);
        status.setText("Memuat model uji GLB…");
        FrameLayout.LayoutParams label = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(status, label);
        setContentView(root);

        try {
            // Filament 1.56.0 exposes the four-argument Java constructor.
            modelViewer = new ModelViewer(surfaceView, Engine.create(),
                    new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
            surfaceView.setOnTouchListener(modelViewer);

            String documentUri = getIntent().getStringExtra(EXTRA_DOCUMENT_URI);
            String asset = getIntent().getStringExtra(EXTRA_ASSET);
            byte[] bytes;
            if (documentUri != null && !documentUri.trim().isEmpty()) {
                bytes = readDocument(Uri.parse(documentUri));
            } else {
                if (asset == null || asset.trim().isEmpty()) asset = DEFAULT_ASSET;
                bytes = readAsset(asset);
            }
            modelViewer.loadModelGlb(ByteBuffer.wrap(bytes));
            modelViewer.transformToUnitCube(new Float3(0.0f, 0.0f, -4.0f));
            String previewLabel = getIntent().getStringExtra(EXTRA_LABEL);
            if (previewLabel != null && !previewLabel.trim().isEmpty()) {
                status.setText(previewLabel);
            } else if (documentUri != null && !documentUri.trim().isEmpty()) {
                status.setText("GLB lokal • pratinjau statis, tanpa animasi");
            } else {
                status.setText("Model uji GLB lokal • bukan model pemain");
            }
        } catch (Exception error) {
            status.setText("Model GLB belum dapat dimuat");
            Toast.makeText(this, "Preview GLB gagal: " + error.getMessage(), Toast.LENGTH_LONG).show();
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

    /** Read a user-selected GLB through the Storage Access Framework with a hard size limit. */
    private byte[] readDocument(Uri uri) throws IOException {
        if (uri == null || !"content".equalsIgnoreCase(uri.getScheme())) {
            throw new IOException("Sumber GLB harus berupa dokumen lokal yang dipilih pengguna.");
        }
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Dokumen GLB tidak dapat dibuka.");
            byte[] chunk = new byte[32 * 1024];
            int count;
            final int maxBytes = 128 * 1024 * 1024;
            while ((count = in.read(chunk)) != -1) {
                if (count == 0) continue;
                if (out.size() > maxBytes - count) {
                    throw new IOException("File GLB melebihi batas 128 MiB.");
                }
                out.write(chunk, 0, count);
            }
            byte[] bytes = out.toByteArray();
            if (bytes.length < 20 || bytes[0] != 'g' || bytes[1] != 'l'
                    || bytes[2] != 'T' || bytes[3] != 'F') {
                throw new IOException("File yang dipilih bukan GLB biner yang valid.");
            }
            return bytes;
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

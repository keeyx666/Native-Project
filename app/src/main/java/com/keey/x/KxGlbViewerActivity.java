package com.keey.x;

import android.app.Activity;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.content.res.AssetManager;
import android.view.Choreographer;

import com.google.android.filament.Camera;
import com.google.android.filament.Engine;
import com.google.android.filament.Renderer;
import com.google.android.filament.Scene;
import com.google.android.filament.SwapChain;
import com.google.android.filament.Viewport;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.gltfio.AssetLoader;
import com.google.android.filament.gltfio.FilamentAsset;
import com.google.android.filament.gltfio.MaterialProvider;
import com.google.android.filament.gltfio.ResourceLoader;
import com.google.android.filament.gltfio.UbershaderProvider;
import com.google.android.filament.gltfio.Animator;
import com.google.android.filament.EntityManager;
import com.google.android.filament.Filament;
import com.google.android.filament.LightManager;
import com.google.android.filament.gltfio.Gltfio;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Native Filament GLB viewer. No WebView, JavaScript, CDN, or network access is used. */
public final class KxGlbViewerActivity extends Activity implements Choreographer.FrameCallback {
    private Engine engine;
    private Renderer renderer;
    private SwapChain swapChain;
    private com.google.android.filament.View filamentView;
    private Scene scene;
    private Camera camera;
    private int lightEntity;
    private UiHelper uiHelper;
    private SurfaceView surfaceView;
    private AssetLoader assetLoader;
    private MaterialProvider materialProvider;
    private FilamentAsset filamentAsset;
    private ResourceLoader resourceLoader;
    private boolean frameScheduled;
    private boolean activityResumed = false;
    private float orbit = 0f;
    private float cameraDistance = 3.2f;
    private float lastX, lastY, lastSpan;
    private String playerName = "Pemain";
    private TextView statusView;
    private TextView animationStatus;
    private Animator glbAnimator;
    private int animationIndex = 0;
    private boolean animationPlaying = false;
    private long animationStartNanos = 0L;
    private float animationDurationSeconds = 0f;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        playerName = getIntent().getStringExtra("player_name");
        if (playerName == null || playerName.trim().isEmpty()) playerName = "Pemain";
        String asset = getIntent().getStringExtra("asset");
        if (asset == null || !(asset.equals("players/hernan_crespo.glb") || asset.equals("players/kevin.glb") || asset.equals("players/thibaut_courtois.glb"))) {
            asset = "players/hernan_crespo.glb";
        }
        buildNativeUi();
        try {
            byte[] glb = readAsset(getAssets(), asset);
            initFilament(glb);
            statusView.setText(playerName + "  •  GLB Native 360°");
        } catch (Throwable error) {
            statusView.setText("Model GLB gagal dimuat: " + error.getMessage());
        }
    }

    private void buildNativeUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(13, 17, 27));
        surfaceView = new SurfaceView(this);
        root.addView(surfaceView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(14));
        header.setBackgroundColor(0xCC111827);
        statusView = new TextView(this);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(15);
        statusView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(statusView);
        TextView hint = new TextView(this);
        hint.setText("Geser untuk memutar  •  Cubit untuk zoom");
        hint.setTextColor(0xFFB9C3D2);
        hint.setTextSize(12);
        header.addView(hint);
        LinearLayout animationRow = new LinearLayout(this);
        animationRow.setOrientation(LinearLayout.HORIZONTAL);
        animationRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView play = new TextView(this);
        play.setText("  ▶ / II  Animasi  ");
        play.setTextColor(Color.WHITE);
        play.setTextSize(13);
        play.setPadding(dp(12), dp(9), dp(12), dp(9));
        play.setBackgroundColor(0xFFB32635);
        play.setOnClickListener(v -> toggleAnimation());
        animationRow.addView(play);
        TextView nextClip = new TextView(this);
        nextClip.setText("  Klip berikutnya  ");
        nextClip.setTextColor(Color.WHITE);
        nextClip.setTextSize(12);
        nextClip.setPadding(dp(10), dp(9), dp(10), dp(9));
        nextClip.setBackgroundColor(0xFF374151);
        nextClip.setOnClickListener(v -> selectNextAnimation());
        animationRow.addView(nextClip);
        animationStatus = new TextView(this);
        animationStatus.setTextColor(0xFFD1D5DB);
        animationStatus.setTextSize(11);
        animationStatus.setPadding(dp(10), 0, 0, 0);
        animationStatus.setText("Memeriksa animasi GLB…");
        animationRow.addView(animationStatus);
        header.addView(animationRow);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(header, hp);
        setContentView(root);
        surfaceView.setOnTouchListener(this::onModelTouch);
    }

    private boolean onModelTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX(); lastY = event.getY(); return true;
            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() >= 2) {
                    float span = pointerSpan(event);
                    if (lastSpan > 0f) cameraDistance = Math.max(1.4f, Math.min(7.0f, cameraDistance - (span - lastSpan) * 0.006f));
                    lastSpan = span;
                } else {
                    float dx = event.getX() - lastX;
                    orbit += dx * 0.008f;
                    lastX = event.getX(); lastY = event.getY();
                }
                updateCamera(); scheduleFrame(); return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() >= 2) lastSpan = pointerSpan(event);
                return true;
            case MotionEvent.ACTION_UP:
                return true;
        }
        return true;
    }

    private float pointerSpan(MotionEvent event) {
        float dx = event.getX(0) - event.getX(1);
        float dy = event.getY(0) - event.getY(1);
        return (float)Math.sqrt(dx * dx + dy * dy);
    }

    private void initFilament(byte[] bytes) {
        Filament.init();
        Gltfio.init();
        engine = Engine.create();
        renderer = engine.createRenderer();
        filamentView = engine.createView();
        scene = engine.createScene();
        camera = engine.createCamera(EntityManager.get().create());
        filamentView.setScene(scene);
        filamentView.setCamera(camera);
        filamentView.setPostProcessingEnabled(true);
        Renderer.ClearOptions clearOptions = new Renderer.ClearOptions();
        clearOptions.clearColor = new float[] {0.05f, 0.07f, 0.11f, 1.0f};
        clearOptions.clear = true;
        renderer.setClearOptions(clearOptions);

        lightEntity = EntityManager.get().create();
        new LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(100000.0f)
                .direction(-0.3f, -0.8f, -0.6f)
                .build(engine, lightEntity);
        scene.addEntity(lightEntity);

        materialProvider = new UbershaderProvider(engine);
        assetLoader = new AssetLoader(engine, materialProvider, EntityManager.get());
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
        buffer.put(bytes).flip();
        filamentAsset = assetLoader.createAsset(buffer);
        if (filamentAsset == null) throw new IllegalStateException("Format GLB tidak dapat dibaca Filament");
        resourceLoader = new ResourceLoader(engine);
        resourceLoader.loadResources(filamentAsset);
        filamentAsset.releaseSourceData();
        glbAnimator = filamentAsset.getInstance().getAnimator();
        if (glbAnimator != null && glbAnimator.getAnimationCount() > 0) {
            animationStatus.setText(glbAnimator.getAnimationCount() + " klip tersedia: " + glbAnimator.getAnimationName(0));
        } else {
            animationStatus.setText("GLB belum memiliki klip animasi");
        }
        scene.addEntities(filamentAsset.getEntities());

        uiHelper = new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK);
        uiHelper.setRenderCallback(new UiHelper.RendererCallback() {
            @Override public void onNativeWindowChanged(Surface surface) {
                if (swapChain != null) engine.destroySwapChain(swapChain);
                swapChain = engine.createSwapChain(surface);
                scheduleFrame();
            }
            @Override public void onDetachedFromSurface() {
                if (swapChain != null) { engine.destroySwapChain(swapChain); swapChain = null; }
            }
            @Override public void onResized(int width, int height) {
                filamentView.setViewport(new Viewport(0, 0, width, height));
                camera.setProjection(45.0, (double) width / Math.max(1, height), 0.1, 100.0,
                        Camera.Fov.VERTICAL);
                updateCamera();
            }
        });
        uiHelper.attachTo(surfaceView);
        updateCamera();
    }

    private void toggleAnimation() {
        if (glbAnimator == null || glbAnimator.getAnimationCount() == 0) {
            if (animationStatus != null) animationStatus.setText("Tidak ada klip animasi di file GLB");
            return;
        }
        animationPlaying = !animationPlaying;
        animationStartNanos = System.nanoTime();
        animationDurationSeconds = 0f;
        if (animationStatus != null) {
            animationStatus.setText(animationPlaying
                    ? "Memutar: " + glbAnimator.getAnimationName(animationIndex)
                    : "Animasi dijeda");
        }
        scheduleFrame();
    }

    private void selectNextAnimation() {
        if (glbAnimator == null || glbAnimator.getAnimationCount() == 0) {
            if (animationStatus != null) animationStatus.setText("Model belum memiliki klip animasi");
            return;
        }
        animationPlaying = false;
        animationIndex = (animationIndex + 1) % glbAnimator.getAnimationCount();
        animationStartNanos = System.nanoTime();
        animationDurationSeconds = 0f;
        glbAnimator.applyAnimation(animationIndex, 0f);
        glbAnimator.updateBoneMatrices();
        if (animationStatus != null) {
            animationStatus.setText("Klip " + (animationIndex + 1) + "/" + glbAnimator.getAnimationCount()
                    + ": " + glbAnimator.getAnimationName(animationIndex));
        }
        scheduleFrame();
    }

    private void updateCamera() {
        if (camera == null) return;
        float x = (float)Math.sin(orbit) * cameraDistance;
        float z = (float)Math.cos(orbit) * cameraDistance;
        camera.lookAt(x, 1.0, z, 0.0, 1.0, 0.0, 0.0, 1.0, 0.0);
        scheduleFrame();
    }

    private void scheduleFrame() {
        if (!frameScheduled && activityResumed && !isFinishing() && swapChain != null) {
            frameScheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override public void doFrame(long frameTimeNanos) {
        frameScheduled = false;
        if (animationPlaying && glbAnimator != null && glbAnimator.getAnimationCount() > 0) {
            float seconds = (frameTimeNanos - animationStartNanos) / 1_000_000_000f;
            float duration = glbAnimator.getAnimationDuration(animationIndex);
            if (duration > 0f) seconds = seconds % duration;
            glbAnimator.applyAnimation(animationIndex, seconds);
            glbAnimator.updateBoneMatrices();
        }
        if (renderer != null && swapChain != null && renderer.beginFrame(swapChain, frameTimeNanos)) {
            renderer.render(filamentView);
            renderer.endFrame();
        }
        if (animationPlaying && activityResumed && swapChain != null && !isFinishing()) scheduleFrame();
    }

    private static byte[] readAsset(AssetManager manager, String path) throws Exception {
        try (InputStream in = manager.open(path); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[32768]; int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toByteArray();
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onResume() {
        super.onResume();
        activityResumed = true;
        scheduleFrame();
    }
    @Override protected void onPause() {
        activityResumed = false;
        if (frameScheduled) {
            Choreographer.getInstance().removeFrameCallback(this);
            frameScheduled = false;
        }
        super.onPause();
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        if (frameScheduled) Choreographer.getInstance().removeFrameCallback(this);
        if (uiHelper != null) uiHelper.detach();
        if (engine != null) {
            if (filamentAsset != null) assetLoader.destroyAsset(filamentAsset);
            if (assetLoader != null) assetLoader.destroy();
            if (resourceLoader != null) resourceLoader.destroy();
            if (materialProvider != null) materialProvider.destroyMaterials();
            if (filamentView != null) engine.destroyView(filamentView);
            if (scene != null) engine.destroyScene(scene);
            if (camera != null) engine.destroyCameraComponent(camera.getEntity());
            if (lightEntity != 0) {
                engine.destroyEntity(lightEntity);
                EntityManager.get().destroy(lightEntity);
            }
            if (renderer != null) engine.destroyRenderer(renderer);
            engine.destroy();
        }
    }
}

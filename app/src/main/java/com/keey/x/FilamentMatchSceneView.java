package com.keey.x;

import android.content.Context;
import android.view.Choreographer;
import android.view.SurfaceView;

import com.google.android.filament.Camera;
import com.google.android.filament.TransformManager;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.gltfio.FilamentAsset;
import com.google.android.filament.utils.ModelViewer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * Native Filament spectator scene for the active AI match.
 *
 * This is an original low-poly stadium / mannequin blockout. It deliberately does not
 * claim to be a PES player model or an animation-ready human rig. Every frame is driven
 * by MatchWorldFrame captured from the same deterministic 60 Hz AI simulation.
 */
public final class FilamentMatchSceneView extends SurfaceView implements Choreographer.FrameCallback {
    private static final String ASSET = "match/keeyx_native_match.glb";
    private static final int PLAYERS = PlayMatch.N;

    private ModelViewer viewer;
    private final int[] playerInstances = new int[PLAYERS];
    private int ballInstance;
    private boolean ready;
    private boolean destroyed;
    private boolean framePosted;
    private long nextRenderNanos;
    private long renderIntervalNanos = 16_666_667L;
    private int cadenceSamples;

    private final MatchWorldFrame frame = new MatchWorldFrame();
    private final float[] transform = new float[16];
    private float cameraX = PlayMatch.LEN * 0.5f;
    private int viewWidth;
    private int viewHeight;

    public FilamentMatchSceneView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        try {
            viewer = new ModelViewer(this, com.google.android.filament.Engine.create(),
                    new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
            byte[] bytes = readAsset();
            viewer.loadModelGlb(ByteBuffer.wrap(bytes));
            resolveSceneEntities();
            configureCamera();
        } catch (Exception ignored) {
            // The existing Canvas spectator renderer remains the safe fallback.
            ready = false;
            viewer = null;
        }
    }

    private byte[] readAsset() throws Exception {
        try (InputStream in = getContext().getAssets().open(ASSET);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[16 * 1024];
            int count;
            while ((count = in.read(chunk)) != -1) out.write(chunk, 0, count);
            return out.toByteArray();
        }
    }

    private void resolveSceneEntities() {
        FilamentAsset asset = viewer.getAsset();
        if (asset == null) throw new IllegalStateException("Match GLB could not be created");
        TransformManager tm = viewer.getEngine().getTransformManager();
        for (int i = 0; i < PLAYERS; i++) {
            int entity = asset.getFirstEntityByName(String.format(java.util.Locale.US, "player_%02d", i));
            if (entity == 0) throw new IllegalStateException("Missing player node " + i);
            int instance = tm.getInstance(entity);
            if (instance == 0) throw new IllegalStateException("Player node has no transform " + i);
            playerInstances[i] = instance;
        }
        int ball = asset.getFirstEntityByName("match_ball");
        if (ball == 0) throw new IllegalStateException("Missing ball node");
        ballInstance = tm.getInstance(ball);
        if (ballInstance == 0) throw new IllegalStateException("Ball node has no transform");
        ready = true;
    }

    public boolean isReady() { return ready && !destroyed && viewer != null; }

    /** Called from PlayMatchView's UI frame after deterministic simulation stepping. */
    public void update(PlayMatch simulation, float alpha) {
        if (!isReady() || simulation == null) return;
        frame.capture(simulation, alpha);
        TransformManager tm = viewer.getEngine().getTransformManager();
        for (int i = 0; i < PLAYERS; i++) {
            float yaw = finite(frame.playerYawRadians[i], 0f);
            // Local mannequin faces +Z; rotate that axis to the simulated +X/+Z heading.
            setTransform(tm, playerInstances[i], finite(frame.playerX[i], 52.5f), 0f,
                    finite(frame.playerZ[i], 34f), (float) (Math.PI * 0.5) - yaw);
        }
        setTransform(tm, ballInstance, finite(frame.ballX, 52.5f),
                Math.max(0.115f, finite(frame.ballY, 0.115f)),
                finite(frame.ballZ, 34f), frame.ballSpin);
        cameraX += (clamp(frame.ballX, 42f, 63f) - cameraX) * 0.075f;
        viewer.getCamera().lookAt(cameraX, 82.0, -28.0,
                cameraX, 0.0, 34.0, 0.0, 1.0, 0.0);
    }

    private void setTransform(TransformManager tm, int instance, float x, float y, float z, float yaw) {
        float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        transform[0] = c;  transform[1] = 0f; transform[2] = -s; transform[3] = 0f;
        transform[4] = 0f; transform[5] = 1f; transform[6] = 0f; transform[7] = 0f;
        transform[8] = s;  transform[9] = 0f; transform[10] = c; transform[11] = 0f;
        transform[12] = x; transform[13] = y; transform[14] = z; transform[15] = 1f;
        tm.setTransform(instance, transform);
    }

    private void configureCamera() {
        if (viewer == null) return;
        viewer.getCamera().setProjection(38.0, 16.0 / 9.0, 0.1, 420.0, Camera.Fov.VERTICAL);
        viewer.getCamera().lookAt(cameraX, 82.0, -28.0,
                cameraX, 0.0, 34.0, 0.0, 1.0, 0.0);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        viewWidth = w;
        viewHeight = h;
        if (viewer != null && w > 0 && h > 0) {
            viewer.getCamera().setProjection(38.0, Math.max(0.1, (double) w / h), 0.1, 420.0,
                    Camera.Fov.VERTICAL);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startFrames();
    }

    @Override protected void onDetachedFromWindow() {
        stopFrames();
        destroyed = true;
        ready = false;
        // ModelViewer owns the engine and invalidates itself when its SurfaceView detaches.
        viewer = null;
        super.onDetachedFromWindow();
    }

    private void startFrames() {
        if (destroyed || viewer == null || framePosted) return;
        refreshCadence();
        nextRenderNanos = 0L;
        cadenceSamples = 0;
        framePosted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stopFrames() {
        if (framePosted) Choreographer.getInstance().removeFrameCallback(this);
        framePosted = false;
        nextRenderNanos = 0L;
    }

    private void refreshCadence() {
        float fps = KxPerf.targetFrameRate(getContext(), true);
        if (!Float.isFinite(fps) || fps < 15f) fps = 30f;
        renderIntervalNanos = Math.max(1L, (long) (1_000_000_000d / fps));
    }

    @Override public void doFrame(long frameTimeNanos) {
        framePosted = false;
        if (destroyed || viewer == null || !isAttachedToWindow()) return;
        if (nextRenderNanos == 0L || frameTimeNanos >= nextRenderNanos) {
            viewer.render(frameTimeNanos);
            nextRenderNanos = frameTimeNanos + renderIntervalNanos;
        }
        if (++cadenceSamples >= 120) {
            cadenceSamples = 0;
            refreshCadence();
        }
        framePosted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

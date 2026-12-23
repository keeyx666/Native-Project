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
 * The stadium and player figures are original procedural blockout geometry. Player
 * segment transforms are driven by the same interpolated 60 Hz AI snapshot. This is
 * not a PES18 skinned model or a substitute for the still-blocked PES18 rig pipeline.
 */
public final class FilamentMatchSceneView extends SurfaceView implements Choreographer.FrameCallback {
    private static final String ASSET = "match/keeyx_native_match.glb";
    private static final int PLAYERS = PlayMatch.N;

    private static final int TORSO = 0;
    private static final int SHORTS = 1;
    private static final int NECK = 2;
    private static final int HEAD = 3;
    private static final int ARM_L = 4;
    private static final int FOREARM_L = 5;
    private static final int HAND_L = 6;
    private static final int ARM_R = 7;
    private static final int FOREARM_R = 8;
    private static final int HAND_R = 9;
    private static final int THIGH_L = 10;
    private static final int SHIN_L = 11;
    private static final int FOOT_L = 12;
    private static final int THIGH_R = 13;
    private static final int SHIN_R = 14;
    private static final int FOOT_R = 15;
    private static final String[] JOINT_NAMES = {
            "torso", "shorts", "neck", "head",
            "arm_l", "forearm_l", "hand_l",
            "arm_r", "forearm_r", "hand_r",
            "thigh_l", "shin_l", "foot_l",
            "thigh_r", "shin_r", "foot_r"
    };

    private ModelViewer viewer;
    private final int[] playerInstances = new int[PLAYERS];
    private final int[][] jointInstances = new int[PLAYERS][JOINT_NAMES.length];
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

    public FilamentMatchSceneView(Context context) {
        super(context);
        setFocusable(false);
        setFocusableInTouchMode(false);
        try {
            viewer = new ModelViewer(this, com.google.android.filament.Engine.create(),
                    new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
            viewer.loadModelGlb(ByteBuffer.wrap(readAsset()));
            resolveSceneEntities();
            configureCamera();
        } catch (Exception ignored) {
            // Existing Canvas spectator renderer remains the safe fallback.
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
            String prefix = String.format(java.util.Locale.US, "player_%02d", i);
            int entity = asset.getFirstEntityByName(prefix);
            if (entity == 0) throw new IllegalStateException("Missing player root " + i);
            int instance = tm.getInstance(entity);
            if (instance == 0) throw new IllegalStateException("Player root has no transform " + i);
            playerInstances[i] = instance;
            for (int joint = 0; joint < JOINT_NAMES.length; joint++) {
                int jointEntity = asset.getFirstEntityByName(prefix + "_" + JOINT_NAMES[joint]);
                if (jointEntity == 0) throw new IllegalStateException("Missing player joint " + prefix + "_" + JOINT_NAMES[joint]);
                int jointInstance = tm.getInstance(jointEntity);
                if (jointInstance == 0) throw new IllegalStateException("Player joint has no transform " + joint);
                jointInstances[i][joint] = jointInstance;
            }
        }
        int ball = asset.getFirstEntityByName("match_ball");
        if (ball == 0) throw new IllegalStateException("Missing ball node");
        ballInstance = tm.getInstance(ball);
        if (ballInstance == 0) throw new IllegalStateException("Ball node has no transform");
        ready = true;
    }

    public boolean isReady() { return ready && !destroyed && viewer != null; }

    /** Called by PlayMatchView after each simulation / interpolation update. */
    public void update(PlayMatch simulation, float alpha) {
        if (!isReady() || simulation == null) return;
        frame.capture(simulation, alpha);
        TransformManager tm = viewer.getEngine().getTransformManager();
        float blend = clamp(Float.isFinite(alpha) ? alpha : 0f, 0f, 1f);
        float simTime = frame.matchTick * PlayMatch.DT + blend * PlayMatch.DT;

        for (int i = 0; i < PLAYERS; i++) {
            float speed = finite(frame.playerSpeedMetersPerSecond[i], 0f);
            float movement = clamp(speed / 6.4f, 0f, 1f);
            boolean keeper = frame.playerState[i] == MatchWorldFrame.STATE_GOALKEEPER;
            float frequency = 1.65f + movement * 2.15f;
            float phase = simTime * frequency * (float) (Math.PI * 2.0) + i * 0.73f;
            float stride = (float) Math.sin(phase);
            float recovery = Math.max(0f, (float) Math.cos(phase));
            float legAmplitude = 0.10f + 0.58f * movement;
            float armAmplitude = 0.08f + 0.47f * movement;
            float kneeLeft = Math.max(0f, -stride) * movement * 0.72f;
            float kneeRight = Math.max(0f, stride) * movement * 0.72f;
            float keeperCrouch = keeper ? 0.20f : 0f;

            float bob = movement * 0.018f * Math.abs(stride);
            float yaw = finite(frame.playerYawRadians[i], 0f);
            setYRotation(tm, playerInstances[i], finite(frame.playerX[i], 52.5f), bob,
                    finite(frame.playerZ[i], 34f), (float) (Math.PI * 0.5) - yaw);

            setZRotation(tm, jointInstances[i][TORSO], 0f, 0.78f, 0f,
                    0.025f + movement * 0.10f + keeperCrouch * 0.15f);
            setZRotation(tm, jointInstances[i][SHORTS], 0f, 0.62f, 0f, -keeperCrouch * 0.18f);
            setYRotation(tm, jointInstances[i][NECK], 0f, 1.38f, 0f, 0f);
            setYRotation(tm, jointInstances[i][HEAD], 0f, 1.52f, 0f,
                    (float) Math.sin(phase * 0.31f) * (0.025f + movement * 0.035f));

            float leftArm = -stride * armAmplitude;
            float rightArm = stride * armAmplitude;
            float leftForearm = -0.06f - recovery * movement * 0.22f;
            float rightForearm = -0.06f - (1f - recovery) * movement * 0.22f;
            if (keeper) {
                leftArm = -0.24f;
                rightArm = 0.24f;
                leftForearm = -0.18f;
                rightForearm = -0.18f;
            }
            setZRotation(tm, jointInstances[i][ARM_L], -0.235f, 1.30f, 0f, leftArm);
            setZRotation(tm, jointInstances[i][FOREARM_L], 0f, -0.31f, 0f, leftForearm);
            setZRotation(tm, jointInstances[i][HAND_L], 0f, -0.27f, 0f, -leftForearm * 0.25f);
            setZRotation(tm, jointInstances[i][ARM_R], 0.235f, 1.30f, 0f, rightArm);
            setZRotation(tm, jointInstances[i][FOREARM_R], 0f, -0.31f, 0f, rightForearm);
            setZRotation(tm, jointInstances[i][HAND_R], 0f, -0.27f, 0f, -rightForearm * 0.25f);

            float leftThigh = stride * legAmplitude;
            float rightThigh = -stride * legAmplitude;
            float leftShin = kneeLeft + keeperCrouch * 0.75f;
            float rightShin = kneeRight + keeperCrouch * 0.75f;
            if (keeper) {
                leftThigh -= 0.12f;
                rightThigh -= 0.12f;
            }
            setZRotation(tm, jointInstances[i][THIGH_L], -0.11f, 0.78f, 0f, leftThigh);
            setZRotation(tm, jointInstances[i][SHIN_L], 0f, -0.40f, 0f, leftShin);
            setZRotation(tm, jointInstances[i][FOOT_L], 0f, -0.38f, 0f, -leftThigh * 0.24f - leftShin * 0.28f);
            setZRotation(tm, jointInstances[i][THIGH_R], 0.11f, 0.78f, 0f, rightThigh);
            setZRotation(tm, jointInstances[i][SHIN_R], 0f, -0.40f, 0f, rightShin);
            setZRotation(tm, jointInstances[i][FOOT_R], 0f, -0.38f, 0f, -rightThigh * 0.24f - rightShin * 0.28f);
        }

        setYRotation(tm, ballInstance, finite(frame.ballX, 52.5f),
                Math.max(0.115f, finite(frame.ballY, 0.115f)),
                finite(frame.ballZ, 34f), finite(frame.ballSpin, 0f));
        cameraX += (clamp(frame.ballX, 42f, 63f) - cameraX) * 0.075f;
        viewer.getCamera().lookAt(cameraX, 82.0, -28.0,
                cameraX, 0.0, 34.0, 0.0, 1.0, 0.0);
    }

    private void setYRotation(TransformManager tm, int instance,
                              float x, float y, float z, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        transform[0] = c;  transform[1] = 0f; transform[2] = -s; transform[3] = 0f;
        transform[4] = 0f; transform[5] = 1f; transform[6] = 0f; transform[7] = 0f;
        transform[8] = s;  transform[9] = 0f; transform[10] = c; transform[11] = 0f;
        transform[12] = x; transform[13] = y; transform[14] = z; transform[15] = 1f;
        tm.setTransform(instance, transform);
    }

    private void setZRotation(TransformManager tm, int instance,
                              float x, float y, float z, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        transform[0] = c;  transform[1] = s;  transform[2] = 0f; transform[3] = 0f;
        transform[4] = -s; transform[5] = c;  transform[6] = 0f; transform[7] = 0f;
        transform[8] = 0f; transform[9] = 0f; transform[10] = 1f; transform[11] = 0f;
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

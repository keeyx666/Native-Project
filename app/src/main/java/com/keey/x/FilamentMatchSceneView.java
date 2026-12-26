package com.keey.x;

import android.content.Context;
import android.view.Choreographer;
import android.view.SurfaceView;

import com.google.android.filament.Camera;
import com.google.android.filament.utils.Utils;
import com.google.android.filament.MaterialInstance;
import com.google.android.filament.RenderableManager;
import com.google.android.filament.TransformManager;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.gltfio.FilamentAsset;
import com.google.android.filament.utils.ModelViewer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;

/** Filament spectator renderer. Placeholder articulation is not a PES18 production rig. */
public final class FilamentMatchSceneView extends SurfaceView implements Choreographer.FrameCallback {
    private static final String ASSET = "match/keeyx_native_match.glb";
    static final String CAMERA_PREFS = "keeyx_match_camera";
    private static final int PLAYERS = PlayMatch.N;
    private static final int TORSO=0, SHORTS=1, NECK=2, HEAD=3, ARM_L=4, FOREARM_L=5, HAND_L=6,
            ARM_R=7, FOREARM_R=8, HAND_R=9, THIGH_L=10, SHIN_L=11, FOOT_L=12, THIGH_R=13, SHIN_R=14, FOOT_R=15;
    private static final String[] JOINT_NAMES = {
            "torso","shorts","neck","head","arm_l","forearm_l","hand_l",
            "arm_r","forearm_r","hand_r","thigh_l","shin_l","foot_l","thigh_r","shin_r","foot_r"
    };

    private static volatile boolean filamentInitialized;

    private static synchronized void ensureFilamentInitialized() {
        if (filamentInitialized) return;
        Utils.INSTANCE.init(); // Kotlin object; Filament utils 1.56.0 exposes an instance method.
        filamentInitialized = true;
    }

    private ModelViewer viewer;
    private final boolean editorPreview;
    private final int editorPreviewPlayer;
    private float editorPreviewSeconds;
    private long editorPreviewLastNanos;
    private float editorPreviewYaw;
    private long editorClubId = -1L;
    private String editorKitId = "home_red";
    private final int[][] appearanceRenderableInstances = new int[PLAYERS][9];
    private final MaterialInstance[][] appearanceBaseMaterials = new MaterialInstance[PLAYERS][9];
    private final MaterialInstance[][] appearanceCustomMaterials = new MaterialInstance[PLAYERS][9];
    private final int[][] appearanceMaterialColors = new int[PLAYERS][9];
    // The integrated GLB contains six explicitly validated PES18 kit atlas materials.
    private final java.util.Map<String, MaterialInstance> pes18KitMaterials = new java.util.HashMap<>();
    private final MaterialInstance[] activePes18KitMaterials = new MaterialInstance[PLAYERS];
    private long homeClubId = -1L, awayClubId = -1L;
    private boolean team0IsHome;
    private final int[] playerInstances = new int[PLAYERS];
    private final int[][] jointInstances = new int[PLAYERS][JOINT_NAMES.length];
    private final int[][] hairStyleInstances = new int[PLAYERS][3];
    private final int[] activeHairStyle = new int[PLAYERS];
    private final int[] jerseyHemInstances = new int[PLAYERS];
    private final int[][] sleeveInstances = new int[PLAYERS][2];
    private final int[][] sockInstances = new int[PLAYERS][2];
    private final int[] officialInstances = new int[MatchOfficials.COUNT];
    private final int[][] officialJointInstances = new int[MatchOfficials.COUNT][JOINT_NAMES.length];
    private final int[] assistantFlagInstances = new int[2];
    private final int[] assistantFlagPoleInstances = new int[2];
    private final MatchSecondaryMotion[] secondaryMotion = new MatchSecondaryMotion[PLAYERS];
    private final int[] secondaryMotionTick = new int[PLAYERS];
    private final int[] secondaryMotionVisualSeed = new int[PLAYERS];
    private int ballInstance;
    private boolean ready, destroyed, framePosted;
    private long nextRenderNanos;
    private long renderIntervalNanos = 16_666_667L;
    private int cadenceSamples;
    private final MatchWorldFrame frame = new MatchWorldFrame();
    private final MatchCameraRig cameraRig = new MatchCameraRig();
    private final float[] transform = new float[16];

    public FilamentMatchSceneView(Context context) {
        this(context, false, -1);
    }

    public FilamentMatchSceneView(Context context, boolean editorPreview) {
        this(context, editorPreview, editorPreview ? 1 : -1);
    }

    /** Select a real outfield or goalkeeper scene model for the appearance editor. */
    public FilamentMatchSceneView(Context context, boolean editorPreview, int previewPlayer) {
        super(context);
        this.editorPreview = editorPreview;
        this.editorPreviewPlayer = editorPreview ? Math.max(0, Math.min(PLAYERS - 1, previewPlayer)) : -1;
        setFocusable(false);
        setFocusableInTouchMode(false);
        java.util.Arrays.fill(secondaryMotionTick, -1);
        java.util.Arrays.fill(secondaryMotionVisualSeed, Integer.MIN_VALUE);
        java.util.Arrays.fill(activeHairStyle, -1);
        for (int i = 0; i < PLAYERS; i++) {
            secondaryMotion[i] = new MatchSecondaryMotion();
            java.util.Arrays.fill(appearanceMaterialColors[i], Integer.MIN_VALUE);
        }
        loadCameraSettings();
        try {
            // Initialize the Filament utils JNI layer before Engine.create().
            ensureFilamentInitialized();
            viewer = new ModelViewer(this, com.google.android.filament.Engine.create(),
                    new UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK), null);
            viewer.loadModelGlb(ByteBuffer.wrap(readAsset()));
            resolveSceneEntities();
            if (editorPreview) configureEditorPreview();
            else configureCamera();
        } catch (LinkageError unavailableNativeRuntime) {
            ready = false;
            viewer = null; // Keep the native Canvas fallback usable if this device cannot load Filament JNI.
        } catch (Exception ignored) {
            ready = false;
            viewer = null; // Caller can reveal the lightweight Canvas preview if Filament is unavailable.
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
        RenderableManager renderables = viewer.getEngine().getRenderableManager();
        final String[] appearanceParts = {
                "torso", "shorts", "sleeve_l", "sleeve_r", "jersey_hem",
                "sock_l", "sock_r", "foot_l", "foot_r"
        };
        for (int i = 0; i < PLAYERS; i++) {
            String prefix = String.format(java.util.Locale.US, "player_%02d", i);
            int entity = asset.getFirstEntityByName(prefix);
            if (entity == 0) throw new IllegalStateException("Missing player root " + i);
            playerInstances[i] = tm.getInstance(entity);
            if (playerInstances[i] == 0) throw new IllegalStateException("Player root transform missing " + i);
            for (int joint = 0; joint < JOINT_NAMES.length; joint++) {
                int jointEntity = asset.getFirstEntityByName(prefix + "_" + JOINT_NAMES[joint]);
                if (jointEntity == 0) throw new IllegalStateException("Missing joint " + prefix + "_" + JOINT_NAMES[joint]);
                jointInstances[i][joint] = tm.getInstance(jointEntity);
                if (jointInstances[i][joint] == 0) throw new IllegalStateException("Joint transform missing " + joint);
            }
            int hem = asset.getFirstEntityByName(prefix + "_jersey_hem");
            if (hem == 0)
                throw new IllegalStateException("Missing dynamic jersey attachment for " + prefix);
            jerseyHemInstances[i] = tm.getInstance(hem);
            if (jerseyHemInstances[i] == 0)
                throw new IllegalStateException("Dynamic jersey attachment transform missing for " + prefix);
            for (int style = 0; style < 3; style++) {
                int hair = asset.getFirstEntityByName(prefix + "_hair_style_" + style);
                if (hair == 0) throw new IllegalStateException("Missing player hair style " + style + " for " + prefix);
                hairStyleInstances[i][style] = tm.getInstance(hair);
                if (hairStyleInstances[i][style] == 0)
                    throw new IllegalStateException("Hair style transform missing for " + prefix);
            }
            int leftSleeve = asset.getFirstEntityByName(prefix + "_sleeve_l");
            int rightSleeve = asset.getFirstEntityByName(prefix + "_sleeve_r");
            if (leftSleeve == 0 || rightSleeve == 0)
                throw new IllegalStateException("Missing jersey sleeves for " + prefix);
            sleeveInstances[i][0] = tm.getInstance(leftSleeve);
            sleeveInstances[i][1] = tm.getInstance(rightSleeve);
            if (sleeveInstances[i][0] == 0 || sleeveInstances[i][1] == 0)
                throw new IllegalStateException("Jersey sleeve transform missing for " + prefix);
            int leftSock = asset.getFirstEntityByName(prefix + "_sock_l");
            int rightSock = asset.getFirstEntityByName(prefix + "_sock_r");
            if (leftSock == 0 || rightSock == 0)
                throw new IllegalStateException("Missing kit socks for " + prefix);
            sockInstances[i][0] = tm.getInstance(leftSock);
            sockInstances[i][1] = tm.getInstance(rightSock);
            if (sockInstances[i][0] == 0 || sockInstances[i][1] == 0)
                throw new IllegalStateException("Kit sock transform missing for " + prefix);

            // Capture the actual renderable/material bindings so saved cosmetic choices can
            // be applied per player without mutating the shared home/away GLB material.
            for (int part = 0; part < appearanceParts.length; part++) {
                int partEntity = asset.getFirstEntityByName(prefix + "_" + appearanceParts[part]);
                if (partEntity == 0) throw new IllegalStateException("Missing appearance mesh " + prefix + "_" + appearanceParts[part]);
                int renderable = renderables.getInstance(partEntity);
                if (renderable == 0) throw new IllegalStateException("Missing renderable " + prefix + "_" + appearanceParts[part]);
                appearanceRenderableInstances[i][part] = renderable;
                appearanceBaseMaterials[i][part] = renderables.getMaterialInstanceAt(renderable, 0);
            }
        }
        resolvePes18KitMaterials(asset);
        for (int i = 0; i < MatchOfficials.COUNT; i++) {
            String prefix = String.format(java.util.Locale.US, "official_%02d", i);
            int root = asset.getFirstEntityByName(prefix);
            if (root == 0) throw new IllegalStateException("Missing 3D official root " + prefix);
            officialInstances[i] = tm.getInstance(root);
            if (officialInstances[i] == 0) throw new IllegalStateException("Official root transform missing " + prefix);
            for (int joint = 0; joint < JOINT_NAMES.length; joint++) {
                int jointEntity = asset.getFirstEntityByName(prefix + "_" + JOINT_NAMES[joint]);
                if (jointEntity == 0) throw new IllegalStateException("Missing official joint " + prefix + "_" + JOINT_NAMES[joint]);
                officialJointInstances[i][joint] = tm.getInstance(jointEntity);
                if (officialJointInstances[i][joint] == 0) throw new IllegalStateException("Official joint transform missing " + joint);
            }
            if (i > 0) {
                int flag = asset.getFirstEntityByName(prefix + "_flag");
                int pole = asset.getFirstEntityByName(prefix + "_flag_pole");
                if (flag == 0 || pole == 0) throw new IllegalStateException("Missing assistant referee flag " + prefix);
                assistantFlagInstances[i - 1] = tm.getInstance(flag);
                assistantFlagPoleInstances[i - 1] = tm.getInstance(pole);
                if (assistantFlagInstances[i - 1] == 0 || assistantFlagPoleInstances[i - 1] == 0)
                    throw new IllegalStateException("Assistant flag transform missing " + prefix);
            }
        }
        int ball = asset.getFirstEntityByName("match_ball");
        if (ball == 0) throw new IllegalStateException("Missing ball node");
        ballInstance = tm.getInstance(ball);
        if (ballInstance == 0) throw new IllegalStateException("Ball transform missing");
        ready = true;
    }


    /**
     * Resolve the six validated PES18 atlas materials embedded by the GLB integrator.
     * Missing entries are deliberately non-fatal: unsupported clubs keep the original kit.
     */
    private void resolvePes18KitMaterials(FilamentAsset asset) {
        pes18KitMaterials.clear();
        if (asset == null || asset.getInstance() == null) return;
        MaterialInstance[] instances = asset.getInstance().getMaterialInstances();
        if (instances == null) return;
        for (MaterialInstance material : instances) {
            if (material == null) continue;
            String name = material.getName();
            if (isValidatedPes18KitMaterialName(name)) pes18KitMaterials.put(name, material);
        }
    }

    private static boolean isValidatedPes18KitMaterialName(String name) {
        if (name == null) return false;
        for (long clubId : new long[]{100L, 101L}) {
            for (String role : new String[]{"P1", "P2", "G1"}) {
                if (("KX_PES18_TEAM_" + clubId + "_" + role).equals(name)) return true;
            }
        }
        return false;
    }

    /** Slot 0 is the user's club; team0IsHome maps simulation slots to fixture sides. */
    public void setMatchTeams(long homeClubId, long awayClubId, boolean team0IsHome) {
        this.homeClubId = homeClubId;
        this.awayClubId = awayClubId;
        this.team0IsHome = team0IsHome;
        java.util.Arrays.fill(activePes18KitMaterials, null);
        if (isReady()) renderSnapshot(0f);
    }

    /** The player's career club supplies its own validated PES18 atlas in editor mode. */
    public void setEditorClubId(long clubId) {
        if (!editorPreview || destroyed) return;
        editorClubId = clubId;
        if (isReady()) renderSnapshot(0f);
    }

    /** Bind the selected P1/P2/G1 atlas only to the preview player's torso primitive. */
    private void applyEditorPes18KitMaterial() {
        if (!editorPreview || viewer == null) return;
        String name = Pes18KitMaterialSelector.materialNameForEditor(editorClubId, editorKitId);
        MaterialInstance selected = name == null ? null : pes18KitMaterials.get(name);
        // Keep the pre-existing cosmetic material for unsupported clubs/selections.
        if (selected == null) return;
        int renderable = appearanceRenderableInstances[editorPreviewPlayer][0];
        if (renderable == 0) return;
        RenderableManager renderables = viewer.getEngine().getRenderableManager();
        MaterialInstance current = renderables.getMaterialInstanceAt(renderable, 0);
        if (current != null && selected.getName().equals(current.getName())) return;
        renderables.setMaterialInstanceAt(renderable, 0, selected);
    }

    /** Apply only to torso; sleeves, skin, hair, shorts and socks remain independently bound. */
    private void applyPes18KitMaterial(int player, boolean goalkeeper) {
        if (editorPreview || viewer == null) return;
        String name = Pes18KitMaterialSelector.materialNameForPlayer(
                player, homeClubId, awayClubId, team0IsHome, goalkeeper);
        MaterialInstance selected = name == null ? null : pes18KitMaterials.get(name);
        if (selected == null) selected = appearanceBaseMaterials[player][0];
        if (selected == null) return;
        int renderable = appearanceRenderableInstances[player][0];
        if (renderable == 0) return;
        RenderableManager renderables = viewer.getEngine().getRenderableManager();
        MaterialInstance current = renderables.getMaterialInstanceAt(renderable, 0);
        if (current != null && selected.getName().equals(current.getName())) {
            activePes18KitMaterials[player] = selected;
            return;
        }
        renderables.setMaterialInstanceAt(renderable, 0, selected);
        activePes18KitMaterials[player] = selected;
    }

    private void configureEditorPreview() {
        FilamentAsset asset = viewer.getAsset();
        RenderableManager renderables = viewer.getEngine().getRenderableManager();
        String selectedPrefix = String.format(java.util.Locale.US, "player_%02d", editorPreviewPlayer);
        for (int entity : asset.getRenderableEntities()) {
            int instance = renderables.getInstance(entity);
            if (instance == 0) continue;
            String name = asset.getName(entity);
            boolean selectedPlayer = name != null
                    && (name.equals(selectedPrefix) || name.startsWith(selectedPrefix + "_"));
            // Layer zero is the only layer visible in the preview camera. Every other
            // player, ball, official, pitch and stadium renderable is hidden, not displaced.
            renderables.setLayerMask(instance, 0xFF, selectedPlayer ? 0x01 : 0x00);
        }
        frame.playerX[editorPreviewPlayer] = 52.5f;
        frame.playerZ[editorPreviewPlayer] = 34f;
        frame.playerYawRadians[editorPreviewPlayer] = 0f;
        frame.playerState[editorPreviewPlayer] = MatchWorldFrame.STATE_IDLE;
        frame.playerVisualSeed[editorPreviewPlayer] = 1;
        frame.ballX = 52.5f;
        frame.ballZ = 34f;
        configureEditorCamera();
    }

    private void configureEditorCamera() {
        if (viewer == null) return;
        float aspect = Math.max(.1f, (float) getWidth() / Math.max(1, getHeight()));
        viewer.getCamera().setProjection(36f, aspect, .05, 100.0, Camera.Fov.VERTICAL);
        viewer.getCamera().lookAt(55.1, 2.25, 38.0,
                52.5, .92, 34.0, 0.0, 1.0, 0.0);
    }

    /** Apply the selected editor options to the real articulated GLB player. */
    public void setEditorAppearance(String kitId, String bootsId, String hairId,
            String sleeveId, String socksId, String movementStyleId) {
        if (!editorPreview || destroyed) return;
        editorKitId = kitId == null ? "" : kitId;
        frame.playerHairStyle[editorPreviewPlayer] = hairStyleIndex(hairId);
        frame.playerSleeveStyle[editorPreviewPlayer] = "long".equalsIgnoreCase(sleeveId) ? 1 : 0;
        frame.playerSocksStyle[editorPreviewPlayer] = socksStyleIndex(socksId);
        frame.playerKitPrimaryColor[editorPreviewPlayer] = kitPrimaryColor(kitId);
        frame.playerKitSecondaryColor[editorPreviewPlayer] = kitSecondaryColor(kitId);
        frame.playerBootColor[editorPreviewPlayer] = bootColor(bootsId);
        frame.playerMovementStyle[editorPreviewPlayer] = movementStyleIndex(movementStyleId);
        frame.playerState[editorPreviewPlayer] = MatchWorldFrame.STATE_IDLE;
        frame.playerX[editorPreviewPlayer] = 52.5f;
        frame.playerZ[editorPreviewPlayer] = 34f;
        if (isReady()) {
            applyPlayerAppearanceMaterials(editorPreviewPlayer);
            renderSnapshot(0f);
        }
    }

    /** Horizontal drag rotates the preview model so the user can inspect front and back. */
    public void rotateEditorPreview(float deltaRadians) {
        if (!editorPreview || !Float.isFinite(deltaRadians)) return;
        editorPreviewYaw += deltaRadians;
        if (editorPreviewYaw > Math.PI * 2f || editorPreviewYaw < -Math.PI * 2f)
            editorPreviewYaw = (float) (editorPreviewYaw % (Math.PI * 2.0));
        if (isReady()) renderSnapshot(0f);
    }

    private void applyPlayerAppearanceMaterials(int player) {
        int primary = frame.playerKitPrimaryColor[player];
        int secondary = frame.playerKitSecondaryColor[player];
        int boots = frame.playerBootColor[player];
        applyAppearanceMaterial(player, 0, primary);
        applyAppearanceMaterial(player, 1, secondary);
        applyAppearanceMaterial(player, 2, primary);
        applyAppearanceMaterial(player, 3, primary);
        applyAppearanceMaterial(player, 4, primary);
        applyAppearanceMaterial(player, 5, primary);
        applyAppearanceMaterial(player, 6, primary);
        applyAppearanceMaterial(player, 7, boots);
        applyAppearanceMaterial(player, 8, boots);
    }

    private void applyAppearanceMaterial(int player, int part, int argb) {
        if (appearanceMaterialColors[player][part] == argb) return;
        int renderable = appearanceRenderableInstances[player][part];
        MaterialInstance base = appearanceBaseMaterials[player][part];
        if (renderable == 0 || base == null || viewer == null) return;
        RenderableManager renderables = viewer.getEngine().getRenderableManager();
        if (argb == 0) {
            // Restore the original team material when the editor chooses the default.
            renderables.setMaterialInstanceAt(renderable, 0, base);
            appearanceMaterialColors[player][part] = 0;
            return;
        }
        MaterialInstance custom = appearanceCustomMaterials[player][part];
        if (custom == null) {
            custom = MaterialInstance.duplicate(base,
                    "kx_player_" + player + "_appearance_" + part);
            appearanceCustomMaterials[player][part] = custom;
        }
        custom.setParameter("baseColorFactor",
                android.graphics.Color.red(argb) / 255f,
                android.graphics.Color.green(argb) / 255f,
                android.graphics.Color.blue(argb) / 255f,
                android.graphics.Color.alpha(argb) / 255f);
        renderables.setMaterialInstanceAt(renderable, 0, custom);
        appearanceMaterialColors[player][part] = argb;
    }

    private static int hairStyleIndex(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "short": return 1;
            case "curly": return 2;
            default: return 0;
        }
    }

    private static int socksStyleIndex(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "long": return 1;
            case "short": return 2;
            case "noguard": return 3;
            default: return 0;
        }
    }

    private static int movementStyleIndex(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "power": return 1;
            case "agile": return 2;
            case "classic": return 3;
            default: return 0;
        }
    }

    private static int kitPrimaryColor(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "home_red": return 0xFFC9273B;
            case "away_white": return 0xFFF0F2F5;
            case "goalkeeper": return 0xFF169A58;
            default: return 0;
        }
    }

    private static int kitSecondaryColor(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "home_red": return 0xFFF6F6F6;
            case "away_white": return 0xFF243044;
            case "goalkeeper": return 0xFF20242C;
            default: return 0;
        }
    }

    private static int bootColor(String value) {
        if (value == null) return 0;
        switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "classic_black": return 0xFF171A20;
            case "white": return 0xFFF7F7F7;
            case "red": return 0xFFDA2639;
            case "blue": return 0xFF2358C8;
            case "gold": return 0xFFB58A2D;
            default: return 0;
        }
    }

    private void advanceEditorPreview(long frameTimeNanos) {
        if (!editorPreview || !isReady()) return;
        if (editorPreviewLastNanos == 0L) {
            editorPreviewLastNanos = frameTimeNanos;
            return;
        }
        float delta = Math.max(0f, Math.min(.05f,
                (frameTimeNanos - editorPreviewLastNanos) / 1_000_000_000f));
        editorPreviewLastNanos = frameTimeNanos;
        editorPreviewSeconds += delta;
        float cycle = editorPreviewSeconds % 8f;
        float speed;
        if (cycle < 1.25f || cycle >= 7.1f) speed = 0f;
        else if (cycle < 2.85f) speed = 1.65f;
        else if (cycle < 5.45f) speed = 4.25f;
        else speed = 6.65f;
        frame.matchTick = Math.max(0, Math.round(editorPreviewSeconds / PlayMatch.DT));
        frame.simulationTick = frame.matchTick;
        frame.playerSpeedMetersPerSecond[editorPreviewPlayer] = speed;
        frame.playerState[editorPreviewPlayer] = speed < .35f ? MatchWorldFrame.STATE_IDLE
                : speed < 2f ? MatchWorldFrame.STATE_WALK
                : speed < 5.5f ? MatchWorldFrame.STATE_RUN : MatchWorldFrame.STATE_SPRINT;
        float movement = Math.max(0f, Math.min(1f, speed / 6.4f));
        float strideLength = 1f + 1.67f * movement;
        if (speed > .05f) frame.playerGaitPhase[editorPreviewPlayer] += speed * delta / strideLength
                * (float) (Math.PI * 2.0);
        frame.playerAccelerationForward[editorPreviewPlayer] = 0f;
        frame.playerAccelerationLateral[editorPreviewPlayer] = 0f;
        frame.ballX = frame.playerX[editorPreviewPlayer];
        frame.ballY = MatchBallPhysics.BALL_RADIUS;
        frame.ballZ = frame.playerZ[editorPreviewPlayer];
        renderSnapshot(0f);
    }

    public boolean isReady() { return ready && !destroyed && viewer != null; }

    /** Update all 22 player roots and their procedural segments from the deterministic AI snapshot. */
    public void update(PlayMatch simulation, float alpha) {
        if (!isReady() || simulation == null) return;
        frame.capture(simulation, alpha);
        renderSnapshot(alpha);
    }

    /** Render a recorded/interpolated world frame through the same PES-inspired 3D match rig. */
    public void updateReplayFrame(MatchWorldFrame replayFrame) {
        if (!isReady() || replayFrame == null) return;
        frame.copyFrom(replayFrame);
        renderSnapshot(0f);
    }

    private void renderSnapshot(float alpha) {
        TransformManager tm = viewer.getEngine().getTransformManager();
        float blend = clamp(Float.isFinite(alpha) ? alpha : 0f, 0f, 1f);
        int absoluteRenderTick = frame.simulationTick > 0 ? frame.simulationTick : frame.matchTick;
        float simTime = absoluteRenderTick * PlayMatch.DT + blend * PlayMatch.DT;

        for (int i = 0; i < PLAYERS; i++) {
            if (editorPreview && i != editorPreviewPlayer) continue;
            applyPlayerAppearanceMaterials(i);
            float speed = finite(frame.playerSpeedMetersPerSecond[i], 0f);
            boolean keeper = frame.playerState[i] == MatchWorldFrame.STATE_GOALKEEPER;
            if (editorPreview) applyEditorPes18KitMaterial();
            else applyPes18KitMaterial(i, keeper);
            int celebrationRole = 0;
            int scorer = frame.celebrationPlayer;
            if (scorer >= 0 && scorer < PLAYERS && i / 11 == scorer / 11 && !keeper) {
                if (i == scorer) {
                    celebrationRole = 1;
                } else {
                    float dx = frame.playerX[i] - frame.playerX[scorer];
                    float dz = frame.playerZ[i] - frame.playerZ[scorer];
                    if (dx * dx + dz * dz <= 100f) celebrationRole = 2;
                }
            }
            boolean primaryAction = frame.actionPlayer == i;
            boolean contactVictim = !primaryAction && frame.contactVictim == i;
            int actionType = primaryAction ? frame.actionType
                    : contactVictim ? PlayMatch.ACTION_CONTACT : PlayMatch.ACTION_NONE;
            float actionSeconds = primaryAction ? frame.actionSeconds
                    : contactVictim ? frame.contactVictimSeconds : 0f;
            float actionDirection = primaryAction ? frame.actionDirection
                    : contactVictim ? frame.contactVictimDirection : 0f;
            float wind = (float) Math.sin(simTime * 0.29f + frame.playerX[i] * 0.013f)
                    * 0.55f + (float) Math.sin(simTime * 0.47f + frame.playerZ[i] * 0.021f) * 0.25f;
            float phaseOffset = (frame.playerVisualSeed[i] & 0x7fff) * 0.00031f;
            MatchAnimationPose.Pose pose = MatchAnimationPose.sample(
                    simTime, speed, phaseOffset, keeper,
                    frame.celebrationSeconds + blend * PlayMatch.DT, celebrationRole,
                    actionType, actionSeconds + blend * PlayMatch.DT, actionDirection,
                    frame.playerAccelerationForward[i], frame.playerAccelerationLateral[i], wind,
                    frame.playerGaitPhase[i], frame.playerMovementStyle[i]);
            // Step the secondary spring only when the fixed 60 Hz match tick advances.
            // Display refresh may be 30/45/60/90/120 Hz; cloth motion stays deterministic.
            int tick = absoluteRenderTick;
            int visualSeed = frame.playerVisualSeed[i];
            if (secondaryMotionTick[i] < 0 || tick < secondaryMotionTick[i]
                    || secondaryMotionVisualSeed[i] != visualSeed) {
                // A substitute inherits neither the previous player's hair/cloth momentum
                // nor their spring state. Keep visual identity and physics identity aligned.
                secondaryMotion[i].reset();
                secondaryMotionTick[i] = tick;
                secondaryMotionVisualSeed[i] = visualSeed;
            } else {
                // Re-sample every missed simulation tick so the result does not depend
                // on whether the display renders at 30, 60, 90 or 120 Hz.
                int steps = Math.min(120, Math.max(0, tick - secondaryMotionTick[i]));
                for (int step = 0; step < steps; step++) {
                    int sampleTick = tick - steps + step + 1;
                    float offset = (sampleTick - tick) * PlayMatch.DT;
                    float sampleTime = sampleTick * PlayMatch.DT;
                    float sampleWind = (float) Math.sin(sampleTime * 0.29f + frame.playerX[i] * 0.013f)
                            * 0.55f + (float) Math.sin(sampleTime * 0.47f + frame.playerZ[i] * 0.021f) * 0.25f;
                    float movement = Math.max(0f, Math.min(1f, speed / 6.4f));
                    float strideLength = 1.0f + 1.67f * movement;
                    float phaseAdvancePerTick = speed * PlayMatch.DT / strideLength
                            * (float) (Math.PI * 2.0);
                    float sampleGaitPhase = frame.playerGaitPhase[i]
                            - (tick - sampleTick) * phaseAdvancePerTick;
                    MatchAnimationPose.Pose secondaryPose = MatchAnimationPose.sample(
                            sampleTime, speed, phaseOffset, keeper,
                            frame.celebrationSeconds + offset, celebrationRole,
                            actionType, actionSeconds + offset, actionDirection,
                            frame.playerAccelerationForward[i], frame.playerAccelerationLateral[i],
                            sampleWind, sampleGaitPhase, frame.playerMovementStyle[i]);
                    secondaryMotion[i].step(secondaryPose.hairSwing, secondaryPose.jerseyFlutter,
                            secondaryPose.shortsFlutter, secondaryPose.sockFlutter, PlayMatch.DT);
                }
                secondaryMotionTick[i] = tick;
            }
            float hairSwing = secondaryMotion[i].hairSwing();
            float jerseyFlutter = secondaryMotion[i].jerseyFlutter();
            float shortsFlutter = secondaryMotion[i].shortsFlutter();
            float sockFlutter = secondaryMotion[i].sockFlutter();
            float yaw = finite(frame.playerYawRadians[i], 0f);

            setYRotation(tm, playerInstances[i], finite(frame.playerX[i], 52.5f),
                    pose.bob + pose.bodyDrop, finite(frame.playerZ[i], 34f) + pose.lateralShift,
                    (float) (Math.PI * 0.5) - yaw + (editorPreview && i == editorPreviewPlayer ? editorPreviewYaw : 0f));
            setZRotationScale(tm, jointInstances[i][TORSO], 0f, .78f, 0f,
                    pose.torso + jerseyFlutter * 0.18f,
                    1f + pose.impactSquash * 0.22f,
                    1f - pose.impactSquash, 1f + pose.impactSquash * 0.12f);
            setZRotation(tm, jointInstances[i][SHORTS], 0f, .62f, 0f, pose.shorts + shortsFlutter);
            setZRotation(tm, jerseyHemInstances[i], 0f, 0f, 0f, jerseyFlutter);
            int hairStyle = Math.max(0, Math.min(2, frame.playerHairStyle[i]));
            for (int style = 0; style < 3; style++) {
                float visibilityScale = style == hairStyle ? 1f : 0.0001f;
                setZRotationScale(tm, hairStyleInstances[i][style], 0f, 0f, 0f,
                        hairSwing, visibilityScale, visibilityScale, visibilityScale);
            }
            activeHairStyle[i] = hairStyle;
            setZRotation(tm, jointInstances[i][NECK], 0f, 1.52f, 0f, 0f);
            setYRotation(tm, jointInstances[i][HEAD], 0f, 1.52f, 0f, pose.head);

            setZRotation(tm, jointInstances[i][ARM_L], -.235f, 1.30f, 0f, pose.leftArm);
            float sleeveLengthScale = frame.playerSleeveStyle[i] == 1 ? 1.58f : 1f;
            setZRotationScale(tm, sleeveInstances[i][0], 0f, 0f, 0f,
                    -jerseyFlutter * 0.42f, 1f, sleeveLengthScale, 1f);
            setZRotation(tm, jointInstances[i][FOREARM_L], 0f, -.31f, 0f, pose.leftForearm);
            setZRotation(tm, jointInstances[i][HAND_L], 0f, -.27f, 0f, pose.leftHand);
            setZRotation(tm, jointInstances[i][ARM_R], .235f, 1.30f, 0f, pose.rightArm);
            setZRotationScale(tm, sleeveInstances[i][1], 0f, 0f, 0f,
                    jerseyFlutter * 0.42f, 1f, sleeveLengthScale, 1f);
            setZRotation(tm, jointInstances[i][FOREARM_R], 0f, -.31f, 0f, pose.rightForearm);
            setZRotation(tm, jointInstances[i][HAND_R], 0f, -.27f, 0f, pose.rightHand);

            setZRotation(tm, jointInstances[i][THIGH_L], -.11f, .78f, 0f, pose.leftThigh);
            setZRotation(tm, jointInstances[i][SHIN_L], 0f, -.40f, 0f, pose.leftShin);
            float socksLengthScale = frame.playerSocksStyle[i] == 1 ? 1.34f
                    : frame.playerSocksStyle[i] == 2 ? 0.72f
                    : frame.playerSocksStyle[i] == 3 ? 0.0001f : 1f;
            setZRotationScale(tm, sockInstances[i][0], 0f, 0f, 0f,
                    sockFlutter, 1f, socksLengthScale, 1f);
            setZRotation(tm, jointInstances[i][FOOT_L], 0f, -.38f, 0f, pose.leftFoot);
            setZRotation(tm, jointInstances[i][THIGH_R], .11f, .78f, 0f, pose.rightThigh);
            setZRotation(tm, jointInstances[i][SHIN_R], 0f, -.40f, 0f, pose.rightShin);
            setZRotationScale(tm, sockInstances[i][1], 0f, 0f, 0f,
                    -sockFlutter, 1f, socksLengthScale, 1f);
            setZRotation(tm, jointInstances[i][FOOT_R], 0f, -.38f, 0f, pose.rightFoot);
        }

        if (editorPreview) {
            configureEditorCamera();
            return;
        }

        // The referee and both assistant referees are full articulated scene entities.
        // Their speed/yaw/positions are captured from the same deterministic 60 Hz simulation.
        for (int i = 0; i < MatchOfficials.COUNT; i++) {
            float officialSpeed = finite(frame.officialSpeedMetersPerSecond[i], 0f);
            MatchAnimationPose.Pose officialPose = MatchAnimationPose.sample(
                    simTime, officialSpeed, 2.3f + i * 1.17f, false);
            float officialYaw = finite(frame.officialYawRadians[i], 0f);
            boolean flagRaised = frame.raisedAssistant == i;
            setYRotation(tm, officialInstances[i],
                    finite(frame.officialX[i], 52.5f), officialPose.bob,
                    finite(frame.officialZ[i], 34f),
                    (float) (Math.PI * 0.5) - officialYaw);
            setZRotation(tm, officialJointInstances[i][TORSO], 0f, .78f, 0f, officialPose.torso);
            setZRotation(tm, officialJointInstances[i][SHORTS], 0f, .62f, 0f, officialPose.shorts);
            setZRotation(tm, officialJointInstances[i][NECK], 0f, 1.38f, 0f, 0f);
            setYRotation(tm, officialJointInstances[i][HEAD], 0f, 1.52f, 0f, officialPose.head);
            setZRotation(tm, officialJointInstances[i][ARM_L], -.235f, 1.30f, 0f, officialPose.leftArm);
            setZRotation(tm, officialJointInstances[i][FOREARM_L], 0f, -.31f, 0f, officialPose.leftForearm);
            setZRotation(tm, officialJointInstances[i][HAND_L], 0f, -.27f, 0f, officialPose.leftHand);
            float rightArm = flagRaised ? 1.32f : officialPose.rightArm;
            float rightForearm = flagRaised ? 0.08f : officialPose.rightForearm;
            float rightHand = flagRaised ? 0f : officialPose.rightHand;
            setZRotation(tm, officialJointInstances[i][ARM_R], .235f, 1.30f, 0f, rightArm);
            setZRotation(tm, officialJointInstances[i][FOREARM_R], 0f, -.31f, 0f, rightForearm);
            setZRotation(tm, officialJointInstances[i][HAND_R], 0f, -.27f, 0f, rightHand);
            setZRotation(tm, officialJointInstances[i][THIGH_L], -.11f, .78f, 0f, officialPose.leftThigh);
            setZRotation(tm, officialJointInstances[i][SHIN_L], 0f, -.40f, 0f, officialPose.leftShin);
            setZRotation(tm, officialJointInstances[i][FOOT_L], 0f, -.38f, 0f, officialPose.leftFoot);
            setZRotation(tm, officialJointInstances[i][THIGH_R], .11f, .78f, 0f, officialPose.rightThigh);
            setZRotation(tm, officialJointInstances[i][SHIN_R], 0f, -.40f, 0f, officialPose.rightShin);
            setZRotation(tm, officialJointInstances[i][FOOT_R], 0f, -.38f, 0f, officialPose.rightFoot);
            if (i > 0) {
                float flagWave = flagRaised ? (float) Math.sin(simTime * 8.0f + i) * 0.11f : 0f;
                setZRotation(tm, assistantFlagInstances[i - 1], 0f, 0f, 0f, flagWave);
                setZRotation(tm, assistantFlagPoleInstances[i - 1], 0f, 0f, 0f, 0f);
            }
        }

        setYRotation(tm, ballInstance, finite(frame.ballX, 52.5f),
                Math.max(.115f, finite(frame.ballY, .115f)), finite(frame.ballZ, 34f), finite(frame.ballSpin, 0f));
        cameraRig.update(frame.ballX, frame.ballZ, simTime);
        float focusX = cameraRig.focusX();
        float focusZ = cameraRig.focusZ();
        viewer.getCamera().lookAt(focusX, cameraRig.cameraHeight(),
                focusZ - cameraRig.cameraDepth(),
                focusX, 0.0, focusZ, 0.0, 1.0, 0.0);
    }

    private void setYRotation(TransformManager tm, int instance, float x, float y, float z, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        transform[0]=c; transform[1]=0f; transform[2]=-s; transform[3]=0f;
        transform[4]=0f; transform[5]=1f; transform[6]=0f; transform[7]=0f;
        transform[8]=s; transform[9]=0f; transform[10]=c; transform[11]=0f;
        transform[12]=x; transform[13]=y; transform[14]=z; transform[15]=1f;
        tm.setTransform(instance, transform);
    }

    private void setZRotation(TransformManager tm, int instance, float x, float y, float z, float angle) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        transform[0]=c; transform[1]=s; transform[2]=0f; transform[3]=0f;
        transform[4]=-s; transform[5]=c; transform[6]=0f; transform[7]=0f;
        transform[8]=0f; transform[9]=0f; transform[10]=1f; transform[11]=0f;
        transform[12]=x; transform[13]=y; transform[14]=z; transform[15]=1f;
        tm.setTransform(instance, transform);
    }

    private void setZRotationScale(TransformManager tm, int instance,
            float x, float y, float z, float angle, float scaleX, float scaleY, float scaleZ) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        transform[0]=c * scaleX; transform[1]=s * scaleX; transform[2]=0f; transform[3]=0f;
        transform[4]=-s * scaleY; transform[5]=c * scaleY; transform[6]=0f; transform[7]=0f;
        transform[8]=0f; transform[9]=0f; transform[10]=scaleZ; transform[11]=0f;
        transform[12]=x; transform[13]=y; transform[14]=z; transform[15]=1f;
        tm.setTransform(instance, transform);
    }

    /**
     * Project a pitch-metre point through the active spectator camera for small 2D overlays
     * (flags/official markers) drawn by PlayMatchView above the Filament surface.
     */
    boolean projectWorldPoint(float worldX, float worldZ, float[] out) {
        if (!isReady() || out == null || out.length < 2 || getWidth() <= 0 || getHeight() <= 0)
            return false;
        float focusX = cameraRig.focusX();
        float focusZ = cameraRig.focusZ();
        double cameraHeight = cameraRig.cameraHeight();
        double cameraDepth = cameraRig.cameraDepth();
        double length = Math.sqrt(cameraHeight * cameraHeight + cameraDepth * cameraDepth);
        double forwardY = -cameraHeight / length;
        double forwardZ = cameraDepth / length;
        double upY = cameraDepth / length;
        double upZ = cameraHeight / length;
        double dx = worldX - focusX;
        double dy = -cameraHeight;
        double dz = worldZ - (focusZ - cameraDepth);
        double depth = dy * forwardY + dz * forwardZ;
        if (!Double.isFinite(depth) || depth <= 0.1) return false;
        double focal = (getHeight() * 0.5) / Math.tan(Math.toRadians(cameraRig.cameraFov() * 0.5));
        // Filament's lookAt handedness makes +pitch-X project toward screen-left.
        out[0] = (float) (getWidth() * 0.5 - dx * focal / depth);
        out[1] = (float) (getHeight() * 0.5 - (dy * upY + dz * upZ) * focal / depth);
        return Float.isFinite(out[0]) && Float.isFinite(out[1]);
    }


    private void loadCameraSettings() {
        android.content.SharedPreferences prefs = getContext().getSharedPreferences(
                CAMERA_PREFS, Context.MODE_PRIVATE);
        cameraRig.configure(
                prefs.getInt("angle", MatchCameraRig.DEFAULT_ANGLE_DEGREES),
                prefs.getInt("distance", MatchCameraRig.DEFAULT_DISTANCE),
                prefs.getInt("fov", MatchCameraRig.DEFAULT_FOV_DEGREES),
                prefs.getBoolean("follow_ball", true),
                prefs.getBoolean("adaptive_zoom", true));
    }

    /** Apply saved/user-selected camera settings without rebuilding the match scene. */
    public void applyCameraSettings(int angle, int distance, int fov,
            boolean followBall, boolean adaptiveZoom) {
        cameraRig.configure(angle, distance, fov, followBall, adaptiveZoom);
        if (viewer != null) {
            viewer.getCamera().setProjection(cameraRig.cameraFov(),
                    Math.max(.1, (double) getWidth() / Math.max(1, getHeight())),
                    .1, 420.0, Camera.Fov.VERTICAL);
        }
    }

    private void configureCamera() {
        if (viewer == null) return;
        cameraRig.reset();
        viewer.getCamera().setProjection(cameraRig.cameraFov(), 16.0 / 9.0, .1, 420.0, Camera.Fov.VERTICAL);
        float focusX = cameraRig.focusX();
        float focusZ = cameraRig.focusZ();
        viewer.getCamera().lookAt(focusX, cameraRig.cameraHeight(),
                focusZ - cameraRig.cameraDepth(),
                focusX, 0.0, focusZ, 0.0, 1.0, 0.0);
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (viewer != null && w > 0 && h > 0) {
            if (editorPreview) configureEditorCamera();
            else viewer.getCamera().setProjection(cameraRig.cameraFov(),
                    Math.max(.1, (double) w / h), .1, 420.0, Camera.Fov.VERTICAL);
        }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); startFrames(); }

    @Override protected void onDetachedFromWindow() {
        stopFrames();
        if (viewer != null) {
            com.google.android.filament.Engine engine = viewer.getEngine();
            for (int player = 0; player < PLAYERS; player++) {
                for (int part = 0; part < appearanceCustomMaterials[player].length; part++) {
                    MaterialInstance custom = appearanceCustomMaterials[player][part];
                    if (custom != null) {
                        int renderable = appearanceRenderableInstances[player][part];
                        MaterialInstance base = appearanceBaseMaterials[player][part];
                        if (renderable != 0 && base != null) {
                            try { engine.getRenderableManager().setMaterialInstanceAt(renderable, 0, base); }
                            catch (Exception ignored) { }
                        }
                        try { engine.destroyMaterialInstance(custom); } catch (Exception ignored) { }
                        appearanceCustomMaterials[player][part] = null;
                    }
                }
            }
        }
        destroyed = true;
        ready = false;
        viewer = null;
        super.onDetachedFromWindow();
    }

    private void startFrames() {
        if (destroyed || viewer == null || framePosted) return;
        refreshCadence(); nextRenderNanos = 0L; cadenceSamples = 0; framePosted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void stopFrames() {
        if (framePosted) Choreographer.getInstance().removeFrameCallback(this);
        framePosted = false; nextRenderNanos = 0L;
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
            if (editorPreview) advanceEditorPreview(frameTimeNanos);
            viewer.render(frameTimeNanos);
            nextRenderNanos = frameTimeNanos + renderIntervalNanos;
        }
        if (++cadenceSamples >= 120) { cadenceSamples = 0; refreshCadence(); }
        framePosted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private static float finite(float value, float fallback) { return Float.isFinite(value) ? value : fallback; }
    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
}

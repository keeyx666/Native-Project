package com.keey.x;

/** Deterministic procedural locomotion pose for the current Filament blockout rig. */
final class MatchAnimationPose {
    static final class Pose {
        final float bob, torso, shorts, head;
        final float leftArm, leftForearm, leftHand;
        final float rightArm, rightForearm, rightHand;
        final float leftThigh, leftShin, leftFoot;
        final float rightThigh, rightShin, rightFoot;

        Pose(float bob, float torso, float shorts, float head,
                float leftArm, float leftForearm, float leftHand,
                float rightArm, float rightForearm, float rightHand,
                float leftThigh, float leftShin, float leftFoot,
                float rightThigh, float rightShin, float rightFoot) {
            this.bob = bob;
            this.torso = torso;
            this.shorts = shorts;
            this.head = head;
            this.leftArm = leftArm;
            this.leftForearm = leftForearm;
            this.leftHand = leftHand;
            this.rightArm = rightArm;
            this.rightForearm = rightForearm;
            this.rightHand = rightHand;
            this.leftThigh = leftThigh;
            this.leftShin = leftShin;
            this.leftFoot = leftFoot;
            this.rightThigh = rightThigh;
            this.rightShin = rightShin;
            this.rightFoot = rightFoot;
        }
    }

    private MatchAnimationPose() { }

    /**
     * @param simTime deterministic simulation time, not wall-clock time
     * @param speedMetersPerSecond current player ground speed
     * @param phaseOffset stable per-player phase to avoid synchronized movement
     * @param goalkeeper true for the goalkeeper's ready stance
     */
    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper) {
        float time = finite(simTime, 0f);
        float speed = clamp(finite(speedMetersPerSecond, 0f), 0f, 9f);
        float offset = finite(phaseOffset, 0f);
        float movement = clamp(speed / 6.4f, 0f, 1f);

        // One full leg cycle stays within a natural walk-to-sprint cadence.
        float cycleHz = 0.85f + movement * 1.55f;
        float phase = time * cycleHz * (float) (Math.PI * 2.0) + offset;
        float stride = (float) Math.sin(phase);
        float recovery = Math.max(0f, (float) Math.cos(phase));
        float crouch = goalkeeper ? 0.20f : 0f;

        // A stationary player must not keep swinging their arms or legs.
        float legAmplitude = movement * (0.12f + 0.52f * movement);
        float armAmplitude = movement * (0.10f + 0.38f * movement);
        float leftKnee = Math.max(0f, -stride) * movement * 0.72f + crouch * 0.75f;
        float rightKnee = Math.max(0f, stride) * movement * 0.72f + crouch * 0.75f;
        float bob = movement * 0.018f * Math.abs(stride);
        float breathing = (float) Math.sin(time * 1.9f + offset * 0.17f) * 0.008f;

        float leftArm = -stride * armAmplitude;
        float rightArm = stride * armAmplitude;
        float leftForearm = -0.06f - recovery * movement * 0.22f;
        float rightForearm = -0.06f - (1f - recovery) * movement * 0.22f;
        if (goalkeeper) {
            leftArm = -0.24f;
            rightArm = 0.24f;
            leftForearm = -0.18f;
            rightForearm = -0.18f;
        }

        float leftThigh = stride * legAmplitude;
        float rightThigh = -stride * legAmplitude;
        if (goalkeeper) {
            leftThigh -= 0.12f;
            rightThigh -= 0.12f;
        }

        return new Pose(
                bob,
                0.012f + breathing + movement * 0.10f + crouch * 0.15f,
                -crouch * 0.18f,
                (float) Math.sin(phase * 0.31f) * (0.006f + movement * 0.029f),
                leftArm, leftForearm, -leftForearm * 0.25f,
                rightArm, rightForearm, -rightForearm * 0.25f,
                leftThigh, leftKnee, -leftThigh * 0.24f - leftKnee * 0.28f,
                rightThigh, rightKnee, -rightThigh * 0.24f - rightKnee * 0.28f);
    }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}

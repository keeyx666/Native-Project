package com.keey.x;

/** Deterministic procedural locomotion pose for the current Filament blockout rig. */
final class MatchAnimationPose {
    static final class Pose {
        final float bob, torso, shorts, head, lateralShift;
        final float bodyDrop, impactSquash;
        /** Secondary motion targets for the separate hair and jersey-hem meshes. */
        final float hairSwing, jerseyFlutter, shortsFlutter, sockFlutter;
        final float leftArm, leftForearm, leftHand;
        final float rightArm, rightForearm, rightHand;
        final float leftThigh, leftShin, leftFoot;
        final float rightThigh, rightShin, rightFoot;

        Pose(float bob, float torso, float shorts, float head, float lateralShift,
                float leftArm, float leftForearm, float leftHand,
                float rightArm, float rightForearm, float rightHand,
                float leftThigh, float leftShin, float leftFoot,
                float rightThigh, float rightShin, float rightFoot,
                float hairSwing, float jerseyFlutter, float shortsFlutter,
                float sockFlutter, float bodyDrop, float impactSquash) {
            this.bob = bob;
            this.torso = torso;
            this.shorts = shorts;
            this.head = head;
            this.lateralShift = lateralShift;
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
            this.hairSwing = hairSwing;
            this.jerseyFlutter = jerseyFlutter;
            this.shortsFlutter = shortsFlutter;
            this.sockFlutter = sockFlutter;
            this.bodyDrop = bodyDrop;
            this.impactSquash = impactSquash;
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
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper, 0f, 0);
    }

    /**
     * @param celebrationSeconds elapsed deterministic goal-stoppage time
     * @param celebrationRole 0 = normal, 1 = scorer, 2 = nearby teammate
     */
    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole) {
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper,
                celebrationSeconds, celebrationRole, PlayMatch.ACTION_NONE, 0f);
    }

    /**
     * Action pose is driven by a deterministic event emitted by PlayMatch.
     * @param actionType PlayMatch.ACTION_* value
     * @param actionSeconds elapsed simulation time since the action started
     */
    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole,
            int actionType, float actionSeconds) {
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper,
                celebrationSeconds, celebrationRole, actionType, actionSeconds, 0f);
    }

    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole,
            int actionType, float actionSeconds, float actionDirection) {
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper,
                celebrationSeconds, celebrationRole, actionType, actionSeconds,
                actionDirection, 0f, 0f, 0f);
    }

    /**
     * Extended physical pose input. Acceleration is measured in the player's local
     * forward/lateral axes; wind is a deterministic ambient gust in [-1, 1].
     */
    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole,
            int actionType, float actionSeconds, float actionDirection,
            float forwardAcceleration, float lateralAcceleration, float windStrength) {
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper,
                celebrationSeconds, celebrationRole, actionType, actionSeconds, actionDirection,
                forwardAcceleration, lateralAcceleration, windStrength, Float.NaN);
    }

    /** Optional gait phase is accumulated from real player travel distance for foot planting. */
    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole,
            int actionType, float actionSeconds, float actionDirection,
            float forwardAcceleration, float lateralAcceleration, float windStrength,
            float distanceDrivenGaitPhase) {
        return sample(simTime, speedMetersPerSecond, phaseOffset, goalkeeper,
                celebrationSeconds, celebrationRole, actionType, actionSeconds, actionDirection,
                forwardAcceleration, lateralAcceleration, windStrength, distanceDrivenGaitPhase, 0);
    }

    static Pose sample(float simTime, float speedMetersPerSecond,
            float phaseOffset, boolean goalkeeper, float celebrationSeconds, int celebrationRole,
            int actionType, float actionSeconds, float actionDirection,
            float forwardAcceleration, float lateralAcceleration, float windStrength,
            float distanceDrivenGaitPhase, int movementStyle) {
        float time = finite(simTime, 0f);
        float speed = clamp(finite(speedMetersPerSecond, 0f), 0f, 9f);
        float offset = finite(phaseOffset, 0f);
        float movement = clamp(speed / 6.4f, 0f, 1f);
        int gaitStyle = Math.max(0, Math.min(3, movementStyle));
        float strideStyle = gaitStyle == 1 ? 1.12f : gaitStyle == 2 ? 0.91f : gaitStyle == 3 ? 1.04f : 1f;
        float armStyle = gaitStyle == 1 ? 0.94f : gaitStyle == 2 ? 1.16f : gaitStyle == 3 ? 1.08f : 1f;
        float cadenceStyle = gaitStyle == 1 ? 0.96f : gaitStyle == 2 ? 1.10f : 1f;
        float accelForward = clamp(finite(forwardAcceleration, 0f), -18f, 18f);
        float accelLateral = clamp(finite(lateralAcceleration, 0f), -18f, 18f);
        float wind = clamp(finite(windStrength, 0f), -1f, 1f);

        // One full leg cycle stays within a natural walk-to-sprint cadence.
        float cycleHz = (0.85f + movement * 1.55f) * cadenceStyle;
        float phase = Float.isFinite(distanceDrivenGaitPhase)
                ? distanceDrivenGaitPhase + offset
                : time * cycleHz * (float) (Math.PI * 2.0) + offset;
        float stride = (float) Math.sin(phase);
        float recovery = Math.max(0f, (float) Math.cos(phase));
        float crouch = goalkeeper ? 0.20f : 0f;

        // A stationary player must not keep swinging their arms or legs.
        float legAmplitude = movement * (0.12f + 0.52f * movement) * strideStyle;
        float armAmplitude = movement * (0.10f + 0.38f * movement) * armStyle;
        float leftKnee = Math.max(0f, -stride) * movement * 0.72f + crouch * 0.75f;
        float rightKnee = Math.max(0f, stride) * movement * 0.72f + crouch * 0.75f;
        float leftShin = leftKnee;
        float rightShin = rightKnee;
        float bob = movement * 0.018f * Math.abs(stride);
        float breathing = (float) Math.sin(time * 1.9f + offset * 0.17f) * 0.008f;

        float leftArm = -stride * armAmplitude;
        float rightArm = stride * armAmplitude;
        float leftForearm = -0.06f - recovery * movement * 0.22f;
        float rightForearm = -0.06f - (1f - recovery) * movement * 0.22f;
        float leftHand = -leftForearm * 0.25f;
        float rightHand = -rightForearm * 0.25f;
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
        float torsoAngle = 0.012f + breathing + movement * (gaitStyle == 1 ? 0.13f : 0.10f) + crouch * 0.15f
                - accelForward * 0.0038f;
        float lateralShift = clamp(-accelLateral * 0.0015f, -0.035f, 0.035f);
        float bodyDrop = -Math.min(0.018f, Math.abs(accelLateral) * 0.0009f);
        float impactSquash = 0f;
        float headRecoil = 0f;
        float actionSide = clamp(finite(actionDirection, 0f), -1f, 1f);

        float actionDuration = actionDuration(actionType);
        float actionProgress = actionDuration <= 0f ? 0f
                : clamp(finite(actionSeconds, 0f) / actionDuration, 0f, 1f);
        float actionPulse = actionDuration <= 0f || actionProgress >= 1f
                ? 0f : (float) Math.sin(Math.PI * actionProgress);
        if (actionPulse > 0f && celebrationRole == 0) {
            switch (actionType) {
                case PlayMatch.ACTION_PASS:
                    rightThigh = lerp(rightThigh, -0.88f, actionPulse);
                    rightShin = lerp(rightShin, 0.58f, actionPulse);
                    leftArm = lerp(leftArm, -0.38f, actionPulse);
                    rightArm = lerp(rightArm, 0.18f, actionPulse);
                    torsoAngle -= 0.085f * actionPulse;
                    break;
                case PlayMatch.ACTION_SHOT:
                    rightThigh = lerp(rightThigh, -1.32f, actionPulse);
                    rightShin = lerp(rightShin, 0.92f, actionPulse);
                    leftArm = lerp(leftArm, -0.62f, actionPulse);
                    rightArm = lerp(rightArm, 0.38f, actionPulse);
                    torsoAngle -= 0.20f * actionPulse;
                    break;
                case PlayMatch.ACTION_TACKLE:
                    leftThigh = lerp(leftThigh, -0.88f, actionPulse);
                    rightThigh = lerp(rightThigh, 0.62f, actionPulse);
                    leftShin = lerp(leftShin, 0.52f, actionPulse);
                    rightShin = lerp(rightShin, 0.20f, actionPulse);
                    leftArm = lerp(leftArm, -0.86f, actionPulse);
                    rightArm = lerp(rightArm, 0.86f, actionPulse);
                    torsoAngle -= 0.16f * actionPulse;
                    break;
                case PlayMatch.ACTION_HEADER:
                    leftArm = lerp(leftArm, -0.58f, actionPulse);
                    rightArm = lerp(rightArm, 0.58f, actionPulse);
                    leftForearm = lerp(leftForearm, -0.22f, actionPulse);
                    rightForearm = lerp(rightForearm, -0.22f, actionPulse);
                    leftThigh = lerp(leftThigh, -0.24f, actionPulse);
                    rightThigh = lerp(rightThigh, 0.30f, actionPulse);
                    leftShin = lerp(leftShin, 0.28f, actionPulse);
                    rightShin = lerp(rightShin, 0.12f, actionPulse);
                    torsoAngle += 0.16f * actionPulse;
                    break;
                case PlayMatch.ACTION_DIVE:
                    if (goalkeeper) {
                        leftArm = lerp(leftArm, actionSide < 0f ? -1.28f : -0.92f, actionPulse);
                        rightArm = lerp(rightArm, actionSide > 0f ? 1.28f : 0.92f, actionPulse);
                        leftForearm = lerp(leftForearm, -0.42f, actionPulse);
                        rightForearm = lerp(rightForearm, -0.42f, actionPulse);
                        leftThigh = lerp(leftThigh, -0.48f, actionPulse);
                        rightThigh = lerp(rightThigh, -0.20f, actionPulse);
                        leftShin = lerp(leftShin, 0.58f, actionPulse);
                        rightShin = lerp(rightShin, 0.42f, actionPulse);
                        torsoAngle -= 0.22f * actionPulse;
                        lateralShift = actionSide * 0.42f * actionPulse;
                    }
                    break;
                case PlayMatch.ACTION_CONTACT:
                    leftArm = lerp(leftArm, -0.72f, actionPulse);
                    rightArm = lerp(rightArm, 0.72f, actionPulse);
                    leftForearm = lerp(leftForearm, -0.34f, actionPulse);
                    rightForearm = lerp(rightForearm, -0.34f, actionPulse);
                    torsoAngle -= (0.20f + actionSide * 0.055f) * actionPulse;
                    lateralShift += actionSide * 0.20f * actionPulse;
                    bodyDrop -= 0.030f * actionPulse;
                    impactSquash = 0.075f * actionPulse;
                    headRecoil = -actionSide * 0.22f * actionPulse;
                    break;
                case PlayMatch.ACTION_SAVE:
                    if (goalkeeper) {
                        leftArm = lerp(leftArm, -1.05f, actionPulse);
                        rightArm = lerp(rightArm, 1.05f, actionPulse);
                        leftForearm = lerp(leftForearm, -0.36f, actionPulse);
                        rightForearm = lerp(rightForearm, -0.36f, actionPulse);
                        leftThigh = lerp(leftThigh, -0.36f, actionPulse);
                        rightThigh = lerp(rightThigh, -0.36f, actionPulse);
                        leftShin = lerp(leftShin, 0.46f, actionPulse);
                        rightShin = lerp(rightShin, 0.46f, actionPulse);
                    }
                    break;
                default:
                    break;
            }
            leftHand = -leftForearm * 0.25f;
            rightHand = -rightForearm * 0.25f;
        }

        float celebration = clamp(finite(celebrationSeconds, 0f), 0f, 3f);
        float celebrationFade = celebrationRole == 0 ? 0f
                : clamp(1f - celebration / 2.8f, 0f, 1f);
        if (celebrationRole == 1) {
            // Scorer raises both arms, opens the chest, and slows the run into a brief celebration.
            leftArm = lerp(leftArm, -1.18f, celebrationFade);
            rightArm = lerp(rightArm, 1.18f, celebrationFade);
            leftForearm = lerp(leftForearm, -0.42f, celebrationFade);
            rightForearm = lerp(rightForearm, -0.42f, celebrationFade);
            leftHand = -leftForearm * 0.15f;
            rightHand = -rightForearm * 0.15f;
            leftThigh *= 1f - celebrationFade * 0.55f;
            rightThigh *= 1f - celebrationFade * 0.55f;
        } else if (celebrationRole == 2) {
            // Nearby teammates spread their arms and jog toward the scorer.
            leftArm = lerp(leftArm, -0.78f, celebrationFade);
            rightArm = lerp(rightArm, 0.78f, celebrationFade);
            leftForearm = lerp(leftForearm, -0.18f, celebrationFade);
            rightForearm = lerp(rightForearm, -0.18f, celebrationFade);
            leftHand = -leftForearm * 0.18f;
            rightHand = -rightForearm * 0.18f;
        }

        // Separate cloth and hair follow the body with a phase delay. These are targets
        // for the fixed-60-Hz damped springs in MatchSecondaryMotion, so they keep moving
        // briefly after a sudden stop instead of snapping to rest with the skeleton.
        // Wind, sprint drag and lateral acceleration all feed the secondary motion.
        // A gust is low-frequency so the clothing never looks like high-frequency noise.
        float gustPhase = time * 0.37f + offset * 0.19f;
        float ambientGust = wind + (float) Math.sin(gustPhase) * 0.18f
                + (float) Math.sin(gustPhase * 0.43f + 1.7f) * 0.10f;
        float hairSwing = (float) Math.sin(phase - 0.72f)
                * movement * (0.018f + 0.060f * movement)
                + ambientGust * 0.014f + accelLateral * 0.0019f;
        float jerseyFlutter = (float) Math.sin(phase * 2.05f - 0.64f)
                * (0.004f + movement * 0.052f)
                + (float) Math.sin(phase * 3.1f + offset) * movement * 0.009f
                + ambientGust * 0.013f + accelForward * 0.0010f + accelLateral * 0.0015f;
        float shortsFlutter = (float) Math.sin(phase * 1.75f + 0.38f)
                * movement * 0.022f + ambientGust * 0.005f + accelForward * 0.0004f;
        // Socks follow the calf with a smaller, quicker fabric response than the jersey.
        float sockFlutter = (float) Math.sin(phase * 2.35f + offset * 0.44f)
                * movement * 0.014f + ambientGust * 0.003f
                + accelLateral * 0.0008f + accelForward * 0.00025f;
        if (actionPulse > 0f && celebrationRole == 0) {
            hairSwing += actionPulse * 0.025f;
            jerseyFlutter += actionPulse * 0.035f;
            shortsFlutter += actionPulse * 0.012f;
            if (actionType == PlayMatch.ACTION_CONTACT) {
                hairSwing += actionPulse * 0.045f;
                jerseyFlutter += actionPulse * 0.055f;
                shortsFlutter += actionPulse * 0.018f;
                sockFlutter += actionPulse * 0.020f;
            }
        }
        if (celebrationRole == 1) {
            hairSwing += celebrationFade * 0.055f;
            jerseyFlutter += celebrationFade * 0.025f;
        } else if (celebrationRole == 2) {
            jerseyFlutter += celebrationFade * 0.012f;
        }

        return new Pose(
                bob + celebrationFade * (celebrationRole == 1 ? 0.045f : 0.018f),
                torsoAngle + celebrationFade * (celebrationRole == 1 ? 0.14f : 0.06f),
                -crouch * 0.18f,
                (float) Math.sin(phase * 0.31f) * (0.006f + movement * 0.029f) + headRecoil,
                lateralShift,
                leftArm, leftForearm, leftHand,
                rightArm, rightForearm, rightHand,
                leftThigh, leftShin, -leftThigh * 0.24f - leftShin * 0.28f,
                rightThigh, rightShin, -rightThigh * 0.24f - rightShin * 0.28f,
                hairSwing, jerseyFlutter, shortsFlutter, sockFlutter, bodyDrop, impactSquash);
    }

    private static float actionDuration(int actionType) {
        switch (actionType) {
            case PlayMatch.ACTION_PASS: return 0.54f;
            case PlayMatch.ACTION_SHOT: return 0.72f;
            case PlayMatch.ACTION_TACKLE: return 0.62f;
            case PlayMatch.ACTION_SAVE: return 0.68f;
            case PlayMatch.ACTION_HEADER: return 0.60f;
            case PlayMatch.ACTION_DIVE: return 0.72f;
            case PlayMatch.ACTION_CONTACT: return 0.44f;
            default: return 0f;
        }
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float finite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}

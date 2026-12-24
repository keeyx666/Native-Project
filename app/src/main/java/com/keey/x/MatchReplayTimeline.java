package com.keey.x;

/**
 * Deterministic playback clock for saved match replays.
 *
 * Frames are sampled at 20 Hz. The timeline owns playback position and speed so
 * end-of-replay, seeking, and restart behavior can be tested without Android UI.
 */
final class MatchReplayTimeline {
    static final float SAMPLE_RATE = 20f;
    private static final float MAX_ELAPSED_SECONDS = 0.10f;

    private final int frameCount;
    private float position;
    private float speed = 1f;
    private boolean playing = true;

    MatchReplayTimeline(int frameCount) {
        if (frameCount < 2) throw new IllegalArgumentException("Replay membutuhkan minimal dua frame.");
        this.frameCount = frameCount;
    }

    boolean isPlaying() { return playing; }
    float position() { return position; }
    float speed() { return speed; }
    int lastFrameIndex() { return frameCount - 1; }

    /** Toggle playback; resuming from the end starts a fresh viewing from frame zero. */
    boolean toggle() {
        if (playing) {
            playing = false;
        } else {
            if (position >= lastFrameIndex()) position = 0f;
            playing = true;
        }
        return playing;
    }

    void pause() {
        playing = false;
    }

    void setSpeed(float value) {
        if (!Float.isFinite(value)) return;
        speed = Math.max(0.25f, Math.min(4f, value));
    }

    void seek(int frame) {
        position = Math.max(0f, Math.min(lastFrameIndex(), frame));
    }

    /**
     * Advance by elapsed wall-clock time. Returns true only on the transition to
     * the final frame, allowing the UI to update its Play/Pause label exactly once.
     */
    boolean advance(float elapsedSeconds) {
        if (!playing) return false;
        float elapsed = Float.isFinite(elapsedSeconds)
                ? Math.max(0f, Math.min(MAX_ELAPSED_SECONDS, elapsedSeconds)) : 0f;
        float next = position + elapsed * SAMPLE_RATE * speed;
        if (next >= lastFrameIndex()) {
            position = lastFrameIndex();
            playing = false;
            return true;
        }
        position = next;
        return false;
    }
}

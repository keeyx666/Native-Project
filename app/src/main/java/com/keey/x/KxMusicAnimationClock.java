package com.keey.x;

final class KxMusicAnimationClock {
    private static final long REVOLUTION_MS = 2400L;
    private static final State STATE = new State();
    private KxMusicAnimationClock() { }
    static synchronized void setPlaying(boolean value) { STATE.setPlaying(value, android.os.SystemClock.uptimeMillis()); }
    static synchronized void setExternalAudioActive(boolean value) {
        STATE.setExternalAudioActive(value, android.os.SystemClock.uptimeMillis());
    }
    static synchronized float angleDegrees() { return STATE.angleDegrees(android.os.SystemClock.uptimeMillis()); }
    static synchronized boolean isAnimating() { return STATE.isAnimating(android.os.SystemClock.uptimeMillis()); }

    static final class State {
        private double angle, speed;
        private long lastTickMs = -1L;
        private boolean targetPlaying;
        private boolean localPlaying;
        private boolean externalAudioActive;
        void setPlaying(boolean value, long nowMs) {
            advance(nowMs);
            localPlaying = value;
            targetPlaying = localPlaying && !externalAudioActive;
        }
        void setExternalAudioActive(boolean value, long nowMs) {
            advance(nowMs);
            externalAudioActive = value;
            targetPlaying = localPlaying && !externalAudioActive;
        }
        float angleDegrees(long nowMs) { advance(nowMs); return (float) (angle % 360.0); }
        boolean isAnimating(long nowMs) { advance(nowMs); return targetPlaying || speed > 0.0; }
        private void advance(long nowMs) {
            if (lastTickMs < 0L) { lastTickMs = nowMs; return; }
            long elapsedMs = Math.max(0L, nowMs - lastTickMs);
            lastTickMs = nowMs;
            if (elapsedMs == 0L) return;
            double seconds = elapsedMs / 1000.0;
            double target = targetPlaying ? 1.0 : 0.0;
            double easing = targetPlaying ? 2.2 : 1.5;
            double decay = Math.exp(-easing * seconds);
            double integratedSpeed = target * seconds + (speed - target) * (1.0 - decay) / easing;
            angle = (angle + integratedSpeed * 1000.0 * 360.0 / REVOLUTION_MS) % 360.0;
            speed = target + (speed - target) * decay;
            if (targetPlaying && Math.abs(1.0 - speed) < 0.003) speed = 1.0;
            if (!targetPlaying && speed < 0.012) speed = 0.0;
        }
    }
}

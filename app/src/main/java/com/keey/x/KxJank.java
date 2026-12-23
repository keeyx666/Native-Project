package com.keey.x;

import android.content.Context;
import android.view.Choreographer;
import android.widget.Toast;

/**
 * Pemantau kelancaran. Hanya berjalan selama ada layar beranimasi (laga, kaset) yang terpasang
 * (acquire/release), supaya layar diam tidak dipaksa menggambar. Bila tersendat terus-menerus,
 * kualitas diturunkan satu tingkat dan diingat untuk pembukaan berikutnya (mode Otomatis saja).
 */
public final class KxJank implements Choreographer.FrameCallback {
    private static final KxJank I = new KxJank();
    private int refs;
    private long last;
    private Context app;
    private final FrameGovernor gov = new FrameGovernor();

    private KxJank() { }

    /** Panggil di thread UI (onAttachedToWindow). */
    public static void acquire(Context c) {
        I.app = c.getApplicationContext();
        if (I.refs++ == 0) {
            I.last = 0;
            I.gov.reset();
            I.gov.setTargetFps(KxPerf.targetFrameRate(I.app, true));
            Choreographer.getInstance().postFrameCallback(I);
        }
    }

    /** Panggil di thread UI (onDetachedFromWindow). */
    public static void release() {
        if (I.refs > 0 && --I.refs == 0) Choreographer.getInstance().removeFrameCallback(I);
    }

    @Override public void doFrame(long frameTimeNanos) {
        if (refs <= 0) return;
        if (last != 0) {
            gov.add(frameTimeNanos - last);
            if (gov.shouldDegrade()) {
                gov.reset();
                if (app != null && KxPerf.learnDegrade(app)) {
                    gov.setTargetFps(KxPerf.targetFrameRate(app, true));
                    try { KxToast.make(app, "Grafis diturunkan otomatis agar tetap lancar", Toast.LENGTH_SHORT).show(); } catch (RuntimeException ignored) { }
                }
            } else if (gov.windowDone() && app != null) {
                // Refresh-mode changes (60/90/120 Hz) update the pacing budget at each sample window.
                gov.setTargetFps(KxPerf.targetFrameRate(app, true));
            }
        }
        last = frameTimeNanos;
        Choreographer.getInstance().postFrameCallback(this);
    }
}

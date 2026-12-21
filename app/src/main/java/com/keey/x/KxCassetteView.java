package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Modern native turntable deck. Album artwork stays upright while the vinyl platter rotates. */
public final class KxCassetteView extends View {
    private final int accent;
    private Bitmap art;
    private boolean playing;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private final RectF body = new RectF();
    private final RectF screen = new RectF();

    public KxCassetteView(Context c, int accent) {
        super(c);
        this.accent = accent;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); KxJank.acquire(getContext()); }
    @Override protected void onDetachedFromWindow() { KxJank.release(); super.onDetachedFromWindow(); }
    public void setArt(Bitmap b) { if (b != art) { art = b; invalidate(); } }
    public void setInfo(String title, String artist) { }
    public void setPlaying(boolean value) { setPlaybackState(value ? "Playing" : "Paused"); }
    public void setPlaybackState(String state) {
        boolean next = "Playing".equalsIgnoreCase(state);
        if (playing != next) { playing = next; invalidate(); }
    }
    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        if (w <= 0 || MeasureSpec.getMode(ws) == MeasureSpec.UNSPECIFIED)
            w = Math.round(getResources().getDisplayMetrics().density * 300);
        int desired = Math.round(w * .66f);
        int h = MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hs)
                : MeasureSpec.getMode(hs) == MeasureSpec.AT_MOST ? Math.min(desired, MeasureSpec.getSize(hs)) : desired;
        setMeasuredDimension(w, h);
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w=getWidth(), h=getHeight(), d=Math.min(w,h), cx=w*.43f, cy=h*.53f;
        float r=Math.min(h*.405f,w*.34f);
        int save=c.save();
        body.set(w*.025f,h*.035f,w*.975f,h*.965f);
        p.setShader(new LinearGradient(0,body.top,w,body.bottom,
                new int[]{0xFF30394D,0xFF090D18,0xFF202A3E},null,Shader.TileMode.CLAMP));
        c.drawRoundRect(body,h*.075f,h*.075f,p); p.setShader(null);
        line.setStrokeWidth(Math.max(1,d*.009f)); line.setColor(KxUi.alpha(accent,0xD8));
        c.drawRoundRect(body,h*.075f,h*.075f,line);
        // Soft illuminated platter surround.
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF050811); c.drawCircle(cx,cy,r*1.13f,p);
        p.setShader(new LinearGradient(cx-r,cy-r,cx+r,cy+r,
                new int[]{KxUi.mix(0xFF202A3B,accent,.52f),0xFF05070D,0xFF202638},null,Shader.TileMode.CLAMP));
        c.drawCircle(cx,cy,r*1.08f,p); p.setShader(null);
        // Rotating platter: only the grooves and radial highlights move.
        int platter=c.save(); c.rotate(playing?KxMusicAnimationClock.angleDegrees():0,cx,cy);
        p.setColor(0xFF080A10); c.drawCircle(cx,cy,r,p);
        line.setStrokeWidth(Math.max(.6f,d*.0022f));
        for(float k=.98f;k>.40f;k-=.025f){ line.setColor(((int)(k*100)%2==0)?0x32FFFFFF:0x26000000); c.drawCircle(cx,cy,r*k,line); }
        line.setStrokeWidth(Math.max(1,d*.004f)); line.setColor(KxUi.alpha(accent,0x99));
        c.drawArc(cx-r*.91f,cy-r*.91f,cx+r*.91f,cy+r*.91f,18,42,false,line);
        c.restoreToCount(platter);
        // Static album label: artwork never spins with the platter.
        float lr=r*.37f;
        p.setColor(0xFF05070B); c.drawCircle(cx,cy,lr*1.08f,p);
        if(art!=null&&!art.isRecycled()&&art.getWidth()>0&&art.getHeight()>0){
            float side=Math.min(art.getWidth(),art.getHeight());
            int x=(art.getWidth()-(int)side)/2,y=(art.getHeight()-(int)side)/2;
            src.set(x,y,x+(int)side,y+(int)side);
            dst.set(Math.round(cx-lr),Math.round(cy-lr),Math.round(cx+lr),Math.round(cy+lr));
            c.save();
            android.graphics.Path artClip=new android.graphics.Path();
            artClip.addCircle(cx,cy,lr,android.graphics.Path.Direction.CW);
            c.clipPath(artClip); c.drawBitmap(art,src,dst,p); c.restore();
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1,d*.003f)); p.setColor(0x88FFFFFF);
            c.drawCircle(cx,cy,lr,p); p.setStyle(Paint.Style.FILL);
        } else {
            p.setColor(accent); c.drawCircle(cx,cy,lr,p);
            p.setColor(0xFFFFFFFF); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
            p.setTextSize(lr*.42f); c.drawText("KeeyX",cx,cy+lr*.14f,p); p.setFakeBoldText(false);
        }
        p.setColor(0xFF05070B); c.drawCircle(cx,cy,Math.max(2,d*.012f),p);
        // Tonearm and controls remain stationary.
        float ax=w*.82f, ay=h*.25f;
        p.setColor(0xFF8995A8); c.drawCircle(ax,ay,d*.052f,p);
        line.setStrokeWidth(d*.022f); line.setColor(0xFFB8C4D8);
        c.drawLine(ax,ay, w*.73f,h*.69f,line);
        p.setColor(0xFF111827); c.drawCircle(w*.73f,h*.69f,d*.035f,p);
        p.setColor(KxUi.alpha(accent,0xCC)); c.drawCircle(w*.73f,h*.69f,d*.014f,p);
        // Right-side status / control display.
        screen.set(w*.77f,h*.76f,w*.93f,h*.88f);
        p.setColor(0xFF080D18); c.drawRoundRect(screen,h*.025f,h*.025f,p);
        line.setStrokeWidth(Math.max(1,d*.004f)); line.setColor(KxUi.alpha(accent,0xAA));
        c.drawRoundRect(screen,h*.025f,h*.025f,line);
        p.setColor(accent); c.drawCircle(w*.81f,h*.82f,d*.012f,p);
        p.setColor(0xFFDDE7FA); p.setTextSize(Math.max(8,d*.035f)); p.setTextAlign(Paint.Align.LEFT);
        c.drawText("KEEY X  •  TURNTABLE",w*.09f,h*.14f,p);
        c.restoreToCount(save);
        if(playing&&isAttachedToWindow()) postInvalidateOnAnimation();
    }
}
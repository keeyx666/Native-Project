package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Native selectable music-player artwork: vinyl, deck, reel, CD, or spectrum. */
final class KxMusicModelView extends View {
    static final String PREF_KEY = "player_visual_model";
    static final String[] IDS = {"vinyl", "cassette", "deck", "reel", "cd", "spectrum", "minimal"};
    static final String[] LABELS = {"Vinyl", "Kaset", "Deck Modern", "Reel", "CD", "Spektrum", "Minimal"};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF();
    private Bitmap art;
    private int accent = 0xFF5AA2FF;
    private int artTone = 0xFF555555;
    private String model = "vinyl";
    private boolean playing;

    KxMusicModelView(Context c) { super(c); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    void setModel(String id) { if (id == null) id = "vinyl"; if (!model.equals(id)) { model = id; invalidate(); } }
    void setAccent(int color) { if (accent != color) { accent = color; invalidate(); } }
    void setArt(Bitmap bitmap) {
        if (art == bitmap) return;
        art = bitmap;
        artTone = bitmap != null && !bitmap.isRecycled() && bitmap.getWidth() > 0 && bitmap.getHeight() > 0
                ? KxArtworkPalette.accent(bitmap, accent) : accent;
        invalidate();
    }
    void setPlaying(boolean value) { if (playing != value) { playing = value; invalidate(); } }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        if (w <= 0) w = Math.round(124 * getResources().getDisplayMetrics().density);
        int desired = Math.round(w * 0.72f);
        int h = MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hs)
                : MeasureSpec.getMode(hs) == MeasureSpec.AT_MOST ? Math.min(desired, MeasureSpec.getSize(hs)) : desired;
        setMeasuredDimension(w, h);
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w=getWidth(), h=getHeight(), d=getResources().getDisplayMetrics().density;
        float pad=3*d; box.set(pad,pad,w-pad,h-pad);
        p.setColor(0xFF090D18); p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(box, 13*d, 13*d, p);
        int frameAccent = "cassette".equals(model) && art != null && !art.isRecycled()
                ? KxUi.mix(artTone, 0xFF090D18, 0.34f) : accent;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f*d); p.setColor(frameAccent);
        c.drawRoundRect(box, 13*d, 13*d, p); p.setStyle(Paint.Style.FILL);
        switch(model) {
            case "cassette": drawCassette(c,w,h,d); break;
            case "deck": drawDeck(c,w,h,d); break;
            case "reel": drawReel(c,w,h,d); break;
            case "cd": drawCd(c,w,h,d); break;
            case "spectrum": drawSpectrum(c,w,h,d); break;
            case "minimal": drawMinimal(c,w,h,d); break;
            default: drawVinyl(c,w,h,d); break;
        }
        if (playing && isAttachedToWindow()) postInvalidateDelayed(80);
    }
    private void drawArtwork(Canvas c, RectF r) {
        if (art != null && !art.isRecycled()) {
            p.setColor(Color.WHITE);
            c.save(); c.clipRect(r);
            RectF dst = new RectF(r);
            float scale=Math.max(r.width()/art.getWidth(),r.height()/art.getHeight());
            float sw=art.getWidth()*scale, sh=art.getHeight()*scale;
            dst.set(r.centerX()-sw/2,r.centerY()-sh/2,r.centerX()+sw/2,r.centerY()+sh/2);
            c.drawBitmap(art,null,dst,p); c.restore();
        } else {
            p.setColor(accent); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(Math.max(10,r.height()*0.20f));
            p.setFakeBoldText(true); c.drawText("KEEYX",r.centerX(),r.centerY()+p.getTextSize()*0.35f,p); p.setFakeBoldText(false);
        }
    }
    private void drawVinyl(Canvas c,float w,float h,float d) {
        float r=Math.min(w,h)*0.43f,cx=w/2,cy=h/2;
        p.setColor(0xFF151A24); c.drawCircle(cx,cy,r,p);
        p.setStyle(Paint.Style.STROKE);
        for(int i=0;i<8;i++){p.setColor(i%2==0?0x447FFFFF:0x33222222);p.setStrokeWidth(1*d);c.drawCircle(cx,cy,r*(0.42f+i*0.065f),p);}
        p.setStyle(Paint.Style.FILL); p.setColor(accent); c.drawCircle(cx,cy,r*0.38f,p);
        c.save(); c.rotate(KxMusicAnimationClock.angleDegrees(), cx, cy);
        drawArtwork(c,new RectF(cx-r*0.34f,cy-r*0.34f,cx+r*0.34f,cy+r*0.34f)); c.restore();
        p.setColor(0xFF05070B);c.drawCircle(cx,cy,2.2f*d,p);
    }
    static boolean shouldAnimateCassetteReels(boolean playing, boolean vip) {
        return playing && vip;
    }

    private void drawCassette(Canvas c,float w,float h,float d) {
        float r=Math.min(w,h);
        RectF body=new RectF(w*.10f,h*.20f,w*.90f,h*.80f);
        boolean hasArt = art != null && !art.isRecycled();
        int trim = hasArt ? KxUi.mix(artTone, 0xFF090D18, 0.34f) : accent;
        int shell = hasArt ? KxUi.mix(0xFF171D29, artTone, 0.42f) : 0xFF171D29;
        p.setStyle(Paint.Style.FILL); p.setColor(shell); c.drawRoundRect(body,13*d,13*d,p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2*d); p.setColor(trim); c.drawRoundRect(body,13*d,13*d,p);
        p.setStyle(Paint.Style.FILL);
        RectF window=new RectF(w*.18f,h*.27f,w*.82f,h*.57f);
        p.setColor(0xFF080C14); c.drawRoundRect(window,6*d,6*d,p);
        drawArtwork(c,new RectF(w*.34f,h*.31f,w*.66f,h*.53f));
        float cy=h*.66f, rr=r*.075f;
        for(float x:new float[]{w*.36f,w*.64f}) {
            p.setColor(0xFF05070B); c.drawCircle(x,cy,rr*1.55f,p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2*d); p.setColor(trim); c.drawCircle(x,cy,rr*1.55f,p);
            p.setStyle(Paint.Style.FILL); c.save(); c.rotate(shouldAnimateCassetteReels(playing, VipStatus.active(getContext())) ? KxMusicAnimationClock.angleDegrees() : 0f,x,cy);
            p.setColor(0xFFDDE6F5);
            for(int i=0;i<6;i++){double a=i*Math.PI/3;c.drawCircle(x+(float)Math.cos(a)*rr,cy+(float)Math.sin(a)*rr,1.5f*d,p);}
            c.restore();
        }
        p.setColor(0xFFB7C3D6); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(7*d);
        c.drawText("KEEYX  •  MUSIC",w*.5f,h*.75f,p);
    }

    private void drawDeck(Canvas c,float w,float h,float d) {
        RectF r=new RectF(w*.09f,h*.12f,w*.91f,h*.88f);
        p.setColor(0xFF242A38);c.drawRoundRect(r,9*d,9*d,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(accent);c.drawRoundRect(r,9*d,9*d,p);p.setStyle(Paint.Style.FILL);
        RectF label=new RectF(w*.17f,h*.2f,w*.83f,h*.42f);drawArtwork(c,label);
        float y=h*.66f,rr=Math.min(w,h)*.13f;
        for(float x:new float[]{w*.34f,w*.66f}){p.setColor(0xFF080B12);c.drawCircle(x,y,rr,p);p.setColor(accent);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);c.drawCircle(x,y,rr,p);p.setStyle(Paint.Style.FILL);c.save();c.rotate(KxMusicAnimationClock.angleDegrees(),x,y);p.setColor(0xFFDDE6F5);for(int i=0;i<6;i++){double a=i*Math.PI/3;c.drawCircle(x+(float)Math.cos(a)*rr*.65f,y+(float)Math.sin(a)*rr*.65f,1.5f*d,p);}c.restore();}
    }
    private void drawReel(Canvas c,float w,float h,float d) {
        p.setColor(0xFF101725);c.drawRoundRect(box,12*d,12*d,p);
        float y=h*.48f,rr=Math.min(w,h)*.27f;
        for(float x:new float[]{w*.31f,w*.69f}){p.setColor(0xFF080B11);c.drawCircle(x,y,rr,p);p.setColor(accent);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3*d);c.drawCircle(x,y,rr,p);p.setStyle(Paint.Style.FILL);c.save();c.rotate(KxMusicAnimationClock.angleDegrees(),x,y);p.setColor(0xFFE6EAF4);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(x,y,x+(float)Math.cos(a)*rr*.8f,y+(float)Math.sin(a)*rr*.8f,p);}c.restore();}
        p.setColor(accent);c.drawRect(w*.43f,y-2*d,w*.57f,y+2*d,p);
        drawArtwork(c,new RectF(w*.39f,h*.72f,w*.61f,h*.83f));
    }
    private void drawCd(Canvas c,float w,float h,float d) {
        float r=Math.min(w,h)*.40f,cx=w/2,cy=h/2;
        p.setShader(new android.graphics.LinearGradient(cx-r,cy-r,cx+r,cy+r,new int[]{0xFF9CA9BD,0xFF202A3C,0xFFE5EAF4,0xFF59667D},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(cx,cy,r,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1*d);p.setColor(0x8899B5D8);
        for(int i=1;i<7;i++)c.drawCircle(cx,cy,r*i/7f,p);
        p.setStyle(Paint.Style.FILL);p.setColor(0xFF0B1020);c.drawCircle(cx,cy,r*.29f,p);
        c.save(); c.rotate(KxMusicAnimationClock.angleDegrees(), cx, cy);
        drawArtwork(c,new RectF(cx-r*.24f,cy-r*.24f,cx+r*.24f,cy+r*.24f)); c.restore();
        p.setColor(0xFF080B12);c.drawCircle(cx,cy,2*d,p);
    }
    private void drawMinimal(Canvas c,float w,float h,float d) {
        float r=Math.min(w,h)*0.34f,cx=w/2,cy=h/2;
        p.setStyle(Paint.Style.FILL);p.setColor(0xFF080B10);c.drawCircle(cx,cy,r*1.22f,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f*d);p.setColor(0xFFC5C9CE);c.drawCircle(cx,cy,r*1.22f,p);
        p.setStyle(Paint.Style.FILL);p.setColor(accent);c.drawCircle(cx,cy,r,p);
        c.save();c.rotate(KxMusicAnimationClock.angleDegrees(),cx,cy);
        drawArtwork(c,new RectF(cx-r*.88f,cy-r*.88f,cx+r*.88f,cy+r*.88f));c.restore();
        p.setColor(0xFF080B10);c.drawCircle(cx,cy,2.2f*d,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f*d);p.setColor(0xFFD6AD58);
        c.drawCircle(cx,cy,r*1.34f,p);p.setStyle(Paint.Style.FILL);
    }
    private void drawSpectrum(Canvas c,float w,float h,float d) {
        drawArtwork(c,new RectF(w*.12f,h*.12f,w*.88f,h*.48f));
        int[] levels={.24f>0?5:4,9,14,8,18,12,7,16,10,5,13,8};
        float gap=w*.018f,bw=(w*.66f-gap*(levels.length-1))/levels.length,x=w*.17f;
        p.setColor(accent);
        for(int i=0;i<levels.length;i++){float factor=playing?(float)(.55+.45*Math.abs(Math.sin(System.nanoTime()/260000000.0+i*.8))):.65f;float bh=h*.34f*levels[i]/18f*factor;c.drawRoundRect(x,h*.84f-bh,x+bw,h*.84f,2*d,2*d,p);x+=bw+gap;}
    }
}

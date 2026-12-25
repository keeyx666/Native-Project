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
    static final String[] IDS = {"vinyl", "deck", "reel", "cd", "spectrum"};
    static final String[] LABELS = {"Vinyl", "Deck", "Reel", "CD", "Spectrum"};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF box = new RectF();
    private Bitmap art;
    private int accent = 0xFF5AA2FF;
    private int artTone = 0xFF555555;
    private String model = "vinyl";
    private boolean playing;

    KxMusicModelView(Context c) { super(c); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    static String normalizeModelId(String id) {
        if (id == null) return "vinyl";
        for (String supported : IDS) if (supported.equals(id)) return supported;
        // Preferences from older versions used cassette/minimal; preserve a valid player by falling back.
        return "vinyl";
    }

    void setModel(String id) {
        String normalized = normalizeModelId(id);
        if (!model.equals(normalized)) { model = normalized; invalidate(); }
    }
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
        int frameAccent = accent;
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
        if ((playing || (VipStatus.active(getContext()) && KxMusicAnimationClock.isAnimating()))
                && isAttachedToWindow()) postInvalidateOnAnimation();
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
    /** Turntable modern: casing metal gelap, platter vinyl beralur, label artwork, dan tonearm. */
    private void drawVinyl(Canvas c,float w,float h,float d) {
        float m=Math.min(w,h), cx=w*.47f, cy=h*.51f, r=m*.365f;
        RectF body=new RectF(w*.035f,h*.055f,w*.965f,h*.945f);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new android.graphics.LinearGradient(body.left,body.top,body.right,body.bottom,
                new int[]{0xFF27639B,0xFF132B4B,0xFF061326,0xFF17416D},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(body,14*d,14*d,p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f*d);
        p.setColor(0xFF4D80B2); c.drawRoundRect(body,14*d,14*d,p);
        RectF inset=new RectF(body.left+4*d,body.top+4*d,body.right-4*d,body.bottom-4*d);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF081A33); c.drawRoundRect(inset,11*d,11*d,p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(.8f*d); p.setColor(0xFF285487);
        c.drawRoundRect(inset,11*d,11*d,p); p.setStyle(Paint.Style.FILL);

        // Platter and record: subtle metallic rim with fine concentric grooves.
        p.setShader(new android.graphics.RadialGradient(cx-r*.10f,cy-r*.16f,r*1.18f,
                new int[]{0xFF1B4776,0xFF0A1A32,0xFF020711},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(cx,cy,r*1.08f,p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.1f*d); p.setColor(KxUi.mix(accent,0xFFB8E5FF,.34f));
        c.drawCircle(cx,cy,r*1.04f,p);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF070B12); c.drawCircle(cx,cy,r,p);
        // Rotate only the vinyl grooves and reflected highlights, never the album artwork.
        c.save(); c.rotate(VipStatus.active(getContext()) ? KxMusicAnimationClock.angleDegrees() : 0f,cx,cy);
        p.setStyle(Paint.Style.STROKE);
        for(int i=0;i<13;i++){
            p.setStrokeWidth((i%3==0?1.05f:.55f)*d);
            p.setColor(i%2==0?0x557CCBFF:0x33466F9C);
            c.drawCircle(cx,cy,r*(.43f+i*.043f),p);
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setShader(new android.graphics.RadialGradient(cx-r*.2f,cy-r*.25f,r*.48f,
                new int[]{KxUi.mix(accent,0xFFFFFFFF,.18f),accent,KxUi.mix(accent,0xFF050914,.72f)},
                null,android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(cx,cy,r*.39f,p); p.setShader(null);
        drawArtwork(c,new RectF(cx-r*.345f,cy-r*.345f,cx+r*.345f,cy+r*.345f));
        p.setColor(0xFFE5EDF8); c.drawCircle(cx,cy,2.1f*d,p);

        // Tonearm assembly with metallic pivot, arm tube, counterweight, and stylus.
        float px=w*.835f, py=h*.235f, ax=w*.72f, ay=h*.68f;
        p.setColor(0xFF05080E); c.drawCircle(px,py,8.2f*d,p);
        p.setShader(new android.graphics.LinearGradient(px-7*d,py-7*d,px+7*d,py+7*d,
                new int[]{0xFFE3EAF4,0xFF56667D,0xFF111A29},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(px,py,6.5f*d,p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(4.2f*d); p.setColor(0xFFB9C7D9);
        c.drawLine(px,py,ax,ay,p);
        p.setStrokeWidth(1.1f*d); p.setColor(0xFFF1F5FA); c.drawLine(px-1*d,py,ax-1*d,ay,p);
        p.setStyle(Paint.Style.FILL); p.setColor(0xFF263449);
        c.drawRoundRect(ax-5*d,ay-3*d,ax+5*d,ay+5*d,2*d,2*d,p);
        p.setColor(0xFF080D16); c.drawCircle(px,py,2*d,p);

        // Two tactile metal controls and a restrained blue status light.
        p.setShader(new android.graphics.RadialGradient(w*.83f,h*.81f,10*d,
                new int[]{0xFFCAD5E4,0xFF52637A,0xFF101827},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawCircle(w*.83f,h*.81f,8*d,p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1*d); p.setColor(0xFF9EADC1);
        c.drawCircle(w*.83f,h*.81f,8*d,p); p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF06101C); c.drawRoundRect(w*.10f,h*.82f,w*.31f,h*.89f,4*d,4*d,p);
        p.setShader(new android.graphics.LinearGradient(w*.10f,h*.82f,w*.31f,h*.89f,
                new int[]{KxUi.mix(accent,0xFFFFFFFF,.25f),accent},null,android.graphics.Shader.TileMode.CLAMP));
        c.drawRoundRect(w*.12f,h*.835f,w*.29f,h*.875f,3*d,3*d,p); p.setShader(null);
    }
    static boolean shouldAnimateCassetteReels(boolean playing, boolean vip) {
        return playing && vip;
    }

    private void drawCassette(Canvas c,float w,float h,float d) {
        float r=Math.min(w,h);
        RectF body=new RectF(w*.10f,h*.20f,w*.90f,h*.80f);
        boolean hasArt = art != null && !art.isRecycled();
        int trim = hasArt ? KxUi.mix(artTone, 0xFF090D18, 0.34f) : accent;
        int shell = hasArt ? KxUi.mix(0xFF102744, artTone, 0.32f) : 0xFF102744;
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
            p.setStyle(Paint.Style.FILL); c.save(); c.rotate(VipStatus.active(getContext()) ? KxMusicAnimationClock.angleDegrees() : 0f,x,cy);
            p.setColor(0xFFDDE6F5);
            for(int i=0;i<6;i++){double a=i*Math.PI/3;c.drawCircle(x+(float)Math.cos(a)*rr,cy+(float)Math.sin(a)*rr,1.5f*d,p);}
            c.restore();
        }
        p.setColor(0xFFB7C3D6); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(7*d);
        c.drawText("KEEYX  •  MUSIC",w*.5f,h*.75f,p);
    }

    private void drawDeck(Canvas c,float w,float h,float d) {
        RectF r=new RectF(w*.09f,h*.12f,w*.91f,h*.88f);
        p.setColor(0xFF102744);c.drawRoundRect(r,9*d,9*d,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(accent);c.drawRoundRect(r,9*d,9*d,p);p.setStyle(Paint.Style.FILL);
        RectF label=new RectF(w*.17f,h*.2f,w*.83f,h*.42f);drawArtwork(c,label);
        float y=h*.66f,rr=Math.min(w,h)*.13f;
        for(float x:new float[]{w*.34f,w*.66f}){p.setColor(0xFF080B12);c.drawCircle(x,y,rr,p);p.setColor(accent);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);c.drawCircle(x,y,rr,p);p.setStyle(Paint.Style.FILL);c.save();c.rotate(VipStatus.active(getContext()) ? KxMusicAnimationClock.angleDegrees() : 0f,x,y);p.setColor(0xFFDDE6F5);for(int i=0;i<6;i++){double a=i*Math.PI/3;c.drawCircle(x+(float)Math.cos(a)*rr*.65f,y+(float)Math.sin(a)*rr*.65f,1.5f*d,p);}c.restore();}
    }
    private void drawReel(Canvas c,float w,float h,float d) {
        p.setColor(0xFF0A1D35);c.drawRoundRect(box,12*d,12*d,p);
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
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.2f*d);p.setColor(KxUi.mix(accent,0xFFD8F1FF,.58f));c.drawCircle(cx,cy,r*1.22f,p);
        p.setStyle(Paint.Style.FILL);p.setColor(accent);c.drawCircle(cx,cy,r,p);
        c.save();c.rotate(KxMusicAnimationClock.angleDegrees(),cx,cy);
        drawArtwork(c,new RectF(cx-r*.88f,cy-r*.88f,cx+r*.88f,cy+r*.88f));c.restore();
        p.setColor(0xFF080B10);c.drawCircle(cx,cy,2.2f*d,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f*d);p.setColor(accent);
        c.drawCircle(cx,cy,r*1.34f,p);p.setStyle(Paint.Style.FILL);
    }
    private void drawSpectrum(Canvas c,float w,float h,float d) {
        drawArtwork(c,new RectF(w*.12f,h*.12f,w*.88f,h*.48f));
        int[] levels={5,9,14,8,18,12,7,16,10,5,13,8};
        float gap=w*.018f,bw=(w*.66f-gap*(levels.length-1))/levels.length,x=w*.17f;
        p.setColor(accent);
        for(int i=0;i<levels.length;i++){float factor=playing?(float)(.55+.45*Math.abs(Math.sin(System.nanoTime()/260000000.0+i*.8))):.65f;float bh=h*.34f*levels[i]/18f*factor;c.drawRoundRect(x,h*.84f-bh,x+bw,h*.84f,2*d,2*d,p);x+=bw+gap;}
    }
}

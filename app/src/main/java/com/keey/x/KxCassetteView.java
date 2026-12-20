package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Vinyl bulat KeeyX dengan warna artwork adaptif dan tonearm berstatus playing/pause/stop. */
public final class KxCassetteView extends View {
    private final int accent, bgColor, cardColor, textColor, lineColor;
    private Bitmap art;
    private int artTone=0xFF7650A8;
    private boolean playing, paused;
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint labelPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src=new Rect(),dst=new Rect();
    private final RectF label=new RectF();
    private final Path clip=new Path(),arm=new Path();

    public KxCassetteView(Context c,int accent) {
        super(c);
        this.accent=accent;
        int[] p=KxUi.lastColors(c);
        bgColor=p[0];cardColor=p[1];textColor=p[2];lineColor=p[6];
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();KxJank.acquire(getContext());}
    @Override protected void onDetachedFromWindow(){KxJank.release();super.onDetachedFromWindow();}

    public void setArt(Bitmap b){
        if(b==art)return;
        art=b;
        if(b!=null&&!b.isRecycled()&&b.getWidth()>0&&b.getHeight()>0)artTone=sampleTone(b);
        invalidate();
    }
    private int sampleTone(Bitmap b){
        long r=0,g=0,bl=0,n=0;
        int sx=Math.max(1,b.getWidth()/24),sy=Math.max(1,b.getHeight()/24);
        for(int y=sy/2;y<b.getHeight();y+=sy)for(int x=sx/2;x<b.getWidth();x+=sx){
            int c=b.getPixel(x,y);int a=(c>>>24)&255;if(a<96)continue;
            int rr=(c>>16)&255,gg=(c>>8)&255,bb=c&255;
            int max=Math.max(rr,Math.max(gg,bb)),min=Math.min(rr,Math.min(gg,bb));
            if(max-min<12)continue;
            r+=rr;g+=gg;bl+=bb;n++;
        }
        if(n==0)return accent;
        return 0xFF000000|((int)(r/n)<<16)|((int)(g/n)<<8)|(int)(bl/n);
    }
    private int tone(){return art!=null&&!art.isRecycled()?KxUi.mix(artTone,bgColor,0.20f):accent;}

    public void setInfo(String title,String artist){/* Metadata ditampilkan di kontrol pemutar. */}
    public void setPlaying(boolean value){setPlaybackState(value?"Playing":"Paused");}
    public void setPlaybackState(String state){
        boolean nextPlaying="Playing".equalsIgnoreCase(state);
        boolean nextPaused="Paused".equalsIgnoreCase(state)||"Preparing".equalsIgnoreCase(state)||"Buffering".equalsIgnoreCase(state);
        if(playing!=nextPlaying||paused!=nextPaused){playing=nextPlaying;paused=nextPaused;invalidate();}
    }

    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws);
        if(w<=0||MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED)w=Math.round(getResources().getDisplayMetrics().density*300);
        int desired=Math.round(w*0.94f);
        int h=MeasureSpec.getMode(hs)==MeasureSpec.EXACTLY?MeasureSpec.getSize(hs):
                MeasureSpec.getMode(hs)==MeasureSpec.AT_MOST?Math.min(desired,MeasureSpec.getSize(hs)):desired;
        setMeasuredDimension(w,h);
    }

    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float size=Math.min(getWidth(),getHeight())*0.94f,cx=getWidth()/2f,cy=getHeight()/2f,rad=size/2f;
        int tone=tone();
        fill.setColor(0xFF08090D);c.drawCircle(cx,cy,rad,fill);
        // Vinyl rim and grooves use the album tone, falling back to active UI accent.
        stroke.setStrokeWidth(Math.max(2f,rad*0.025f));stroke.setColor(KxUi.alpha(tone,0.92f));
        c.drawCircle(cx,cy,rad*0.975f,stroke);
        stroke.setStrokeWidth(Math.max(1f,rad*0.009f));stroke.setColor(KxUi.alpha(textColor,0.26f));
        c.drawCircle(cx,cy,rad*0.91f,stroke);
        for(int i=0;i<9;i++){
            stroke.setStrokeWidth(Math.max(1f,rad*0.003f));
            stroke.setColor(KxUi.alpha(i%2==0?textColor:tone,i%2==0?0.14f:0.22f));
            c.drawCircle(cx,cy,rad*(0.88f-i*0.045f),stroke);
        }
        int save=c.save();
        c.rotate(playing?KxMusicAnimationClock.angleDegrees():0f,cx,cy);
        stroke.setStrokeWidth(Math.max(2f,rad*0.018f));stroke.setColor(KxUi.alpha(textColor,0.34f));
        for(int i=0;i<4;i++){
            float a=(float)(Math.PI*2*i/4.0);
            c.drawLine(cx+(float)Math.cos(a)*rad*0.69f,cy+(float)Math.sin(a)*rad*0.69f,
                    cx+(float)Math.cos(a)*rad*0.82f,cy+(float)Math.sin(a)*rad*0.82f,stroke);
        }
        c.restoreToCount(save);

        float lr=rad*0.34f;
        label.set(cx-lr,cy-lr,cx+lr,cy+lr);
        fill.setColor(KxUi.mix(tone,bgColor,0.34f));c.drawCircle(cx,cy,lr*1.08f,fill);
        if(art!=null&&!art.isRecycled()&&art.getWidth()>0&&art.getHeight()>0){
            int bw=art.getWidth(),bh=art.getHeight(),side=Math.min(bw,bh);
            src.set((bw-side)/2,(bh-side)/2,(bw+side)/2,(bh+side)/2);
            dst.set(Math.round(label.left),Math.round(label.top),Math.round(label.right),Math.round(label.bottom));
            int cs=c.save();clip.reset();clip.addCircle(cx,cy,lr,Path.Direction.CW);c.clipPath(clip);
            c.drawBitmap(art,src,dst,bitmapPaint);c.restoreToCount(cs);
        }else{
            fill.setColor(KxUi.mix(cardColor,bgColor,0.20f));c.drawCircle(cx,cy,lr,fill);
            labelPaint.setColor(tone);labelPaint.setTypeface(Typeface.DEFAULT_BOLD);
            labelPaint.setTextAlign(Paint.Align.CENTER);labelPaint.setTextSize(lr*0.9f);
            c.drawText("KX",cx,cy+lr*0.3f,labelPaint);
        }
        fill.setColor(0xFF08090D);c.drawCircle(cx,cy,rad*0.035f,fill);
        stroke.setStrokeWidth(Math.max(1f,rad*0.008f));stroke.setColor(KxUi.alpha(textColor,0.45f));
        c.drawCircle(cx,cy,rad*0.035f,stroke);

        drawTonearm(c,cx,cy,rad,tone);
        if(playing&&isAttachedToWindow())postInvalidateOnAnimation();
    }

    private void drawTonearm(Canvas c,float cx,float cy,float rad,int tone){
        // Pivot sits outside the upper-right edge. Stop parks the arm; pause lifts it;
        // playback lowers the stylus onto the outer groove.
        float px=cx+rad*0.77f,py=cy-rad*0.70f;
        float tx,ty;
        if(playing){tx=cx+rad*0.12f;ty=cy+rad*0.43f;}
        else if(paused){tx=cx+rad*0.28f;ty=cy+rad*0.31f;}
        else{tx=cx+rad*0.78f;ty=cy-rad*0.02f;}
        arm.reset();arm.moveTo(px,py);
        arm.cubicTo(px-rad*0.05f,py+rad*0.18f,tx+rad*0.16f,ty-rad*0.20f,tx,ty);
        stroke.setStrokeWidth(rad*0.075f);stroke.setColor(KxUi.alpha(0xFF090A10,0.96f));c.drawPath(arm,stroke);
        stroke.setStrokeWidth(rad*0.038f);stroke.setColor(KxUi.alpha(KxUi.mix(textColor,tone,0.28f),0.98f));c.drawPath(arm,stroke);
        fill.setColor(KxUi.mix(0xFFBFC4D0,tone,0.30f));c.drawCircle(px,py,rad*0.095f,fill);
        stroke.setStrokeWidth(rad*0.018f);stroke.setColor(KxUi.alpha(tone,0.95f));c.drawCircle(px,py,rad*0.095f,stroke);
        // Headshell and stylus.
        c.save();c.rotate(playing?18f:(paused?12f:0f),tx,ty);
        fill.setColor(KxUi.mix(0xFFB8BBC7,tone,0.24f));
        RectF head=new RectF(tx-rad*0.055f,ty-rad*0.035f,tx+rad*0.055f,ty+rad*0.035f);
        c.drawRoundRect(head,rad*0.018f,rad*0.018f,fill);
        stroke.setStrokeWidth(rad*0.012f);stroke.setColor(tone);c.drawLine(tx,ty+rad*0.025f,tx-rad*0.025f,ty+rad*0.065f,stroke);
        c.restore();
    }
}

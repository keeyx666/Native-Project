package com.keey.x;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.Path;
import android.view.View;

/** Pemutar KeeyX berbentuk piringan vinyl bulat; artwork menjadi label tengah. */
public final class KxCassetteView extends View {
    private final int accent, bgColor, cardColor, textColor, lineColor;
    private Bitmap art;
    private boolean playing;
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect src=new Rect(),dst=new Rect();
    private final RectF disc=new RectF(),label=new RectF();
    private final Path clip=new Path();

    public KxCassetteView(Context c,int accent) {
        super(c);
        this.accent=accent;
        int[] palette=KxUi.lastColors(c);
        bgColor=palette[0];cardColor=palette[1];textColor=palette[2];lineColor=palette[6];
        stroke.setStyle(Paint.Style.STROKE);
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();KxJank.acquire(getContext());}
    @Override protected void onDetachedFromWindow(){KxJank.release();super.onDetachedFromWindow();}
    public void setArt(Bitmap b){if(b!=art){art=b;invalidate();}}
    public void setInfo(String title,String artist){/* Judul/artis ditampilkan oleh kontrol pemutar di sekeliling vinyl. */}
    public void setPlaying(boolean value){if(value!=playing){playing=value;invalidate();}}

    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws);
        if(w<=0||MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED)w=Math.round(getResources().getDisplayMetrics().density*300);
        int desired=Math.round(w*0.94f);
        int h=MeasureSpec.getMode(hs)==MeasureSpec.EXACTLY?MeasureSpec.getSize(hs):
                MeasureSpec.getMode(hs)==MeasureSpec.AT_MOST?Math.min(desired,MeasureSpec.getSize(hs)):desired;
        setMeasuredDimension(w,h);
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float size=Math.min(getWidth(),getHeight())*0.94f;
        float cx=getWidth()/2f,cy=getHeight()/2f,rad=size/2f;
        disc.set(cx-rad,cy-rad,cx+rad,cy+rad);
        fill.setColor(0xFF08090D);canvas.drawCircle(cx,cy,rad,fill);
        // Outer vinyl rim and subtle purple glow rings.
        stroke.setStrokeWidth(Math.max(2f,rad*0.025f));stroke.setColor(KxUi.alpha(accent,0xE8));
        canvas.drawCircle(cx,cy,rad*0.975f,stroke);
        stroke.setStrokeWidth(Math.max(1f,rad*0.009f));stroke.setColor(KxUi.alpha(textColor,0x44));
        canvas.drawCircle(cx,cy,rad*0.91f,stroke);
        // Fine concentric grooves.
        for(int i=0;i<9;i++){
            float rr=rad*(0.88f-i*0.045f);
            stroke.setStrokeWidth(Math.max(1f,rad*0.003f));
            stroke.setColor(KxUi.alpha(i%2==0?textColor:accent,i%2==0?0x24:0x30));
            canvas.drawCircle(cx,cy,rr,stroke);
        }
        // Rotating specular marks, synced to display refresh through the shared animation clock.
        int save=canvas.save();
        canvas.rotate(playing?KxMusicAnimationClock.angleDegrees():0f,cx,cy);
        stroke.setStrokeWidth(Math.max(2f,rad*0.018f));
        stroke.setColor(KxUi.alpha(textColor,0x55));
        for(int i=0;i<4;i++){
            float a=(float)(Math.PI*2*i/4.0);
            float x1=cx+(float)Math.cos(a)*rad*0.69f,y1=cy+(float)Math.sin(a)*rad*0.69f;
            float x2=cx+(float)Math.cos(a)*rad*0.82f,y2=cy+(float)Math.sin(a)*rad*0.82f;
            canvas.drawLine(x1,y1,x2,y2,stroke);
        }
        canvas.restoreToCount(save);
        // Center label and album art are circular on every layout.
        float lr=rad*0.34f;
        label.set(cx-lr,cy-lr,cx+lr,cy+lr);
        fill.setColor(KxUi.mix(accent,bgColor,0.35f));canvas.drawCircle(cx,cy,lr*1.08f,fill);
        if(art!=null&&!art.isRecycled()&&art.getWidth()>0&&art.getHeight()>0){
            int bw=art.getWidth(),bh=art.getHeight(),side=Math.min(bw,bh);
            src.set((bw-side)/2,(bh-side)/2,(bw+side)/2,(bh+side)/2);
            dst.set(Math.round(label.left),Math.round(label.top),Math.round(label.right),Math.round(label.bottom));
            int clipSave=canvas.save();clip.reset();clip.addCircle(cx,cy,lr,Path.Direction.CW);canvas.clipPath(clip);
            canvas.drawBitmap(art,src,dst,bitmapPaint);canvas.restoreToCount(clipSave);
        }else{
            fill.setColor(KxUi.mix(cardColor,bgColor,0.2f));canvas.drawCircle(cx,cy,lr,fill);
            android.graphics.Paint p=new android.graphics.Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(accent);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(lr*0.9f);
            canvas.drawText("KX",cx,cy+lr*0.3f,p);
        }
        fill.setColor(0xFF08090D);canvas.drawCircle(cx,cy,rad*0.035f,fill);
        stroke.setStrokeWidth(Math.max(1f,rad*0.008f));stroke.setColor(KxUi.alpha(textColor,0x70));
        canvas.drawCircle(cx,cy,rad*0.035f,stroke);
        if(playing&&isAttachedToWindow())postInvalidateOnAnimation();
    }
}

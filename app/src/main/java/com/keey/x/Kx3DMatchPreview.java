package com.keey.x;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Pratinjau awal Match Engine 3D: lapangan perspektif, 22 model pemain sederhana dan bola bergerak. */
final class Kx3DMatchPreview extends GLSurfaceView {
    Kx3DMatchPreview(Context c) {
        super(c);
        setEGLContextClientVersion(2);
        setRenderer(new PitchRenderer());
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        setKeepScreenOn(true);
    }

    private static final class PitchRenderer implements GLSurfaceView.Renderer {
        private static final String VS = "attribute vec3 aPosition; uniform mat4 uMvp; void main(){ gl_Position=uMvp*vec4(aPosition,1.0); gl_PointSize=7.0;}";
        private static final String FS = "precision mediump float; uniform vec4 uColor; void main(){ gl_FragColor=uColor;}";
        private int program, pos, mvp, color;
        private final float[] projection=new float[16], view=new float[16], vp=new float[16], model=new float[16], mvpMat=new float[16];
        private long start;
        @Override public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
            GLES20.glClearColor(0.025f,0.12f,0.07f,1f); GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            int v=shader(GLES20.GL_VERTEX_SHADER,VS), f=shader(GLES20.GL_FRAGMENT_SHADER,FS);
            program=GLES20.glCreateProgram(); GLES20.glAttachShader(program,v); GLES20.glAttachShader(program,f); GLES20.glLinkProgram(program);
            pos=GLES20.glGetAttribLocation(program,"aPosition"); mvp=GLES20.glGetUniformLocation(program,"uMvp"); color=GLES20.glGetUniformLocation(program,"uColor"); start=System.currentTimeMillis();
        }
        private int shader(int type,String src){ int s=GLES20.glCreateShader(type); GLES20.glShaderSource(s,src); GLES20.glCompileShader(s); return s; }
        @Override public void onSurfaceChanged(GL10 gl,int w,int h){ GLES20.glViewport(0,0,w,h); float ratio=(float)w/Math.max(1,h); Matrix.frustumM(projection,0,-ratio,ratio,-1,1,2,30); Matrix.setLookAtM(view,0,0,10,13,0,0,0,0,1,0); Matrix.multiplyMM(vp,0,projection,0,view,0); }
        @Override public void onDrawFrame(GL10 gl){
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT); GLES20.glUseProgram(program);
            Matrix.setIdentityM(model,0); Matrix.multiplyMM(mvpMat,0,vp,0,model,0);
            // Lapangan dan garis putih.
            draw(new float[]{-5,0,-8, 5,0,-8, 5,0,8, -5,0,8},GLES20.GL_TRIANGLE_FAN,0.08f,0.34f,0.16f,1);
            line(-5.0f,0,-8,5,0,-8); line(5,0,-8,5,0,8); line(5,0,8,-5,0,8); line(-5,0,8,-5,0,-8);
            line(-5,0,0,5,0,0); circle(0,0,0,1.0f); box(-5,0,-3,5,0,3); box(-5,0,-7,5,0,7);
            float t=(System.currentTimeMillis()-start)/1000f;
            float[] px=new float[22], pz=new float[22];
            for(int i=0;i<22;i++){
                boolean home=i<11; int n=i%11;
                float baseX=(home?-2.8f:2.8f)+((n%4)-1.5f)*0.72f;
                float baseZ=-6.0f+(n/4)*2.25f+(home?0.35f:-0.35f);
                float run=(float)Math.sin(t*2.4f+i*1.7f)*0.12f;
                // Pergerakan ringan tanpa bola agar formasi tetap hidup.
                px[i]=baseX+run; pz[i]=baseZ+(float)Math.sin(t*.72f+i)*.10f;
            }
            // Sirkulasi bola: kontrol/dribble, operan antar-rekan, lalu tembakan ke arah gawang.
            int cycle=(int)(t/5.2f);
            int side=(cycle/3)%2;
            int first=side*11;
            int from=first+(cycle%3)*3%11;
            int to=first+((cycle%3)*3+4)%11;
            float phase=(t%5.2f)/5.2f;
            float bx,bz,by=.105f;
            if(phase<.48f){
                float dribble=(float)Math.sin(t*8.0f)*.10f;
                bx=px[from]+.18f+dribble; bz=pz[from]+.12f;
                // Pemain pembawa bola bergerak maju sambil menjaga jarak bola dari kaki.
                px[from]+=(float)Math.sin(t*1.7f)*.10f;
            }else{
                float flight=(phase-.48f)/.52f;
                boolean shot=(cycle%3)==2;
                float tx=shot?(side==0?4.55f:-4.55f):px[to];
                float tz=shot?0f:pz[to];
                float smooth=flight*flight*(3f-2f*flight);
                bx=px[from]+(tx-px[from])*smooth;
                bz=pz[from]+(tz-pz[from])*smooth;
                by=.105f+(float)Math.sin(flight*Math.PI)*(shot?.72f:.34f);
            }
            for(int i=0;i<22;i++){
                boolean home=i<11;
                player(px[i],pz[i],home?0.12f:0.85f,home?0.32f:0.16f,home?0.95f:0.22f,t+i);
            }
            sphereDot(bx,by,bz,.075f,1f,1f,1f);
        }
        private void player(float x,float z,float r,float g,float b,float phase){
            // Figur 3D volumetrik: badan, celana, kepala, rambut, wajah, lengan dan kaki.
            // Siklus langkah berulang: ayunan kaki berlawanan, lutut terangkat, lengan mengimbangi.
            float gait=phase*2.4f;
            float stride=(float)Math.sin(gait);
            float lift=Math.max(0f,(float)Math.cos(gait));
            float swing=stride*.17f;
            float bob=(float)Math.abs(Math.sin(gait*2f))*.018f;
            int variant=(int)Math.abs(Math.sin(phase*0.37f)*4f);
            float sr=variant==0?.48f:variant==1?.72f:variant==2?.84f:.63f;
            float sg=variant==0?.31f:variant==1?.55f:variant==2?.69f:.43f;
            float sb=variant==0?.22f:variant==1?.38f:variant==2?.50f:.29f;
            // Bayangan dan sepatu.
            draw(new float[]{x-.24f,.012f,z-.16f,x+.24f,.012f,z-.16f,x+.24f,.012f,z+.16f,x-.24f,.012f,z+.16f},GLES20.GL_TRIANGLE_FAN,0,0,0,0.30f);
            ellipsoid(x-.075f,.075f,z+.025f,.085f,.055f,.15f,.035f,.035f,.04f);
            ellipsoid(x+.075f,.075f,z+.025f,.085f,.055f,.15f,.035f,.035f,.04f);
            // Kaki dan kaus kaki dengan ayunan berlawanan.
            float leftFootX=x-.09f+swing, rightFootX=x+.09f-swing;
            float leftFootY=.055f+lift*.105f, rightFootY=.055f+(1f-lift)*.105f;
            float leftKneeX=x-.075f+swing*.42f, rightKneeX=x+.075f-swing*.42f;
            float leftKneeY=.18f+lift*.025f, rightKneeY=.18f+(1f-lift)*.025f;
            limb(x-.065f,.29f-bob,z,leftKneeX,leftKneeY,z+.015f,.052f,.052f,.90f,.90f,.88f);
            limb(leftKneeX,leftKneeY,z,leftFootX,leftFootY,z+.025f,.043f,.045f,.90f,.90f,.88f);
            limb(x+.065f,.29f-bob,z,rightKneeX,rightKneeY,z+.015f,.052f,.052f,.90f,.90f,.88f);
            limb(rightKneeX,rightKneeY,z,rightFootX,rightFootY,z+.025f,.043f,.045f,.90f,.90f,.88f);
            ellipsoid(leftFootX,.045f+lift*.10f,z+.075f,.075f,.035f,.12f,.035f,.035f,.04f);
            ellipsoid(rightFootX,.045f+(1f-lift)*.10f,z+.075f,.075f,.035f,.12f,.035f,.035f,.04f);
            // Celana dan torso berbentuk anatomis sederhana.
            ellipsoid(x,.285f-bob,z,.16f,.14f,.105f,.10f,.11f,.14f);
            ellipsoid(x,.535f-bob,z,.145f,.245f,.105f,r,g,b);
            // Kerah dan aksen jersey.
            line(x-.045f,.735f,z+.012f,x,.69f,z+.095f); line(x,.69f,z+.095f,x+.045f,.735f,z+.012f);
            // Lengan atas dan bawah.
            float armSwing=stride*.075f;
            limb(x-.135f,.66f-bob,z,x-.225f-armSwing,.43f,z+.015f,.052f,.046f,r*.92f,g*.92f,b*.92f);
            limb(x+.135f,.66f-bob,z,x+.225f+armSwing,.43f,z+.015f,.052f,.046f,r*.92f,g*.92f,b*.92f);
            ellipsoid(x-.225f-armSwing,.415f,z+.015f,.043f,.065f,.043f,sr,sg,sb);
            ellipsoid(x+.225f+armSwing,.415f,z+.015f,.043f,.065f,.043f,sr,sg,sb);
            // Leher dan kepala 3D dengan rambut, telinga, mata dan hidung.
            ellipsoid(x,.765f,z,.052f,.075f,.052f,sr,sg,sb);
            ellipsoid(x,.885f,z,.092f,.125f,.085f,sr,sg,sb);
            ellipsoid(x,.967f,z-.008f,.095f,.052f,.088f,.10f,.075f,.055f);
            ellipsoid(x-.094f,.88f,z,.018f,.035f,.025f,sr*.9f,sg*.9f,sb*.9f);
            ellipsoid(x+.094f,.88f,z,.018f,.035f,.025f,sr*.9f,sg*.9f,sb*.9f);
            // Wajah menghadap sisi kamera (+Z): mata, hidung dan mulut.
            ellipsoid(x-.033f,.895f,z+.078f,.012f,.009f,.008f,.055f,.045f,.035f);
            ellipsoid(x+.033f,.895f,z+.078f,.012f,.009f,.008f,.055f,.045f,.035f);
            ellipsoid(x,.866f,z+.086f,.012f,.022f,.012f,sr*.82f,sg*.82f,sb*.82f);
            ellipsoid(x,.838f,z+.079f,.025f,.006f,.006f,.28f,.12f,.10f);
        }
        private void limb(float ax,float ay,float az,float bx,float by,float bz,float rx,float rz,float cr,float cg,float cb){
            float mx=(ax+bx)*.5f,my=(ay+by)*.5f,mz=(az+bz)*.5f;
            float len=(float)Math.sqrt((ax-bx)*(ax-bx)+(ay-by)*(ay-by)+(az-bz)*(az-bz));
            ellipsoid(mx,my,mz,rx,len*.58f,rz,cr,cg,cb);
            ellipsoid(bx,by,bz,rx,rx,rz,cr,cg,cb);
        }
        private void ellipsoid(float x,float y,float z,float rx,float ry,float rz,float cr,float cg,float cb){
            final int rings=8, sectors=12;
            float[] v=new float[rings*sectors*6*3]; int k=0;
            for(int i=0;i<rings;i++){
                double a1=-Math.PI/2+Math.PI*i/rings, a2=-Math.PI/2+Math.PI*(i+1)/rings;
                for(int j=0;j<sectors;j++){
                    double b1=2*Math.PI*j/sectors,b2=2*Math.PI*(j+1)/sectors;
                    float[][] q={point(x,y,z,rx,ry,rz,a1,b1),point(x,y,z,rx,ry,rz,a2,b1),point(x,y,z,rx,ry,rz,a2,b2),point(x,y,z,rx,ry,rz,a1,b1),point(x,y,z,rx,ry,rz,a2,b2),point(x,y,z,rx,ry,rz,a1,b2)};
                    for(float[] a:q){v[k++]=a[0];v[k++]=a[1];v[k++]=a[2];}
                }
            }
            draw(v,GLES20.GL_TRIANGLES,cr,cg,cb,1f);
        }
        private float[] point(float x,float y,float z,float rx,float ry,float rz,double a,double b){return new float[]{x+(float)(Math.cos(a)*Math.cos(b))*rx,y+(float)Math.sin(a)*ry,z+(float)(Math.cos(a)*Math.sin(b))*rz};}
        private void sphereDot(float x,float y,float z,float s,float r,float g,float b){ ellipsoid(x,y,z,s,s,s,r,g,b); }
        private void line(float x,float y,float z,float X,float Y,float Z){ draw(new float[]{x,y,z,X,Y,Z},GLES20.GL_LINES,0.94f,0.94f,0.88f,1); }
        private void circle(float x,float y,float z,float rad){ for(int i=0;i<32;i++){ double a=i*Math.PI*2/32,b=(i+1)*Math.PI*2/32; line(x+(float)Math.cos(a)*rad,y,z+(float)Math.sin(a)*rad,x+(float)Math.cos(b)*rad,y,z+(float)Math.sin(b)*rad); } }
        private void box(float x,float y,float z,float X,float Y,float Z){ line(x,y,z,X,y,z); line(X,y,z,X,y,Z); line(X,y,Z,x,y,Z); line(x,y,Z,x,y,z); }
        private void draw(float[] data,int mode,float r,float g,float b,float a){ FloatBuffer buf=ByteBuffer.allocateDirect(data.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer(); buf.put(data).position(0); GLES20.glUniformMatrix4fv(mvp,1,false,vp,0); GLES20.glUniform4f(color,r,g,b,a); GLES20.glEnableVertexAttribArray(pos); GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,0,buf); GLES20.glDrawArrays(mode,0,data.length/3); GLES20.glDisableVertexAttribArray(pos); }
    }
}

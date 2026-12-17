package dev.glassnav;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** A local, layered test scene. All of its pixels come from the same RenderNode as the lens. */
final class Landscape extends View implements Glass.Backdrop {
    private static final int[][] PALETTES = {
        {0xff152d60,0xffbe83a3,0xffffc29a,0xfffff4c9,0xffa47390,0xff5a587c,0xff263856,0xff11233d,0xff695988,0xffff9268},
        {0xff062843,0xff1b9baf,0xffa9eed8,0xffffffde,0xff55a7ad,0xff247b90,0xff16546b,0xff082d46,0xff088399,0xff57ebc2},
        {0xff281a56,0xff9f498e,0xffff886b,0xffffd9a7,0xffad5276,0xff6e396b,0xff3b245b,0xff151634,0xff623b85,0xffff5572},
        {0xff07112c,0xff1d3971,0xff5579b3,0xffe0f4ff,0xff36528a,0xff23386a,0xff102249,0xff080f2e,0xff24346d,0xff658bea}
    };
    private static final float[] SUN = {.64f,.36f,.58f,.38f};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RenderNode scene = new RenderNode("GlassNav.Preview");
    private ValueAnimator transition;
    private final int[] colors;
    private float sun;
    private boolean changed = true;
    private int selected;
    Landscape(Context context, int index) {
        super(context);
        selected=index;
        colors=PALETTES[index].clone();
        sun=SUN[index];
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override public RenderNode layer() { return scene; }

    void change(int index) {
        if (index == selected) return;
        if (transition != null) transition.cancel();
        selected=index;
        int[] from=colors.clone();
        float old=sun;
        ArgbEvaluator mixer=new ArgbEvaluator();
        transition=ValueAnimator.ofFloat(0f,1f);
        transition.setDuration(520);
        transition.addUpdateListener(a -> {
            float t=(float)a.getAnimatedValue();
            for (int i=0;i<colors.length;i++) colors[i]=(Integer)mixer.evaluate(t,from[i],PALETTES[index][i]);
            sun=old+(SUN[index]-old)*t;
            changed=true;
            invalidate();
        });
        transition.start();
    }
    @Override protected void onDetachedFromWindow() {
        if (transition != null) transition.cancel();
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        scene.setPosition(0,0,w,h); changed=true;
    }
    @Override protected void onDraw(Canvas c) {
        if (!c.isHardwareAccelerated()) { drawScene(c); return; }
        if (changed || !scene.hasDisplayList()) {
            Canvas frame=scene.beginRecording();
            try { drawScene(frame); } finally { scene.endRecording(); }
            changed=false;
        }
        c.drawRenderNode(scene);
    }

    private void drawScene(Canvas c) {
        float w=getWidth(), h=getHeight(), scale=Math.min(w/390f,h/620f);
        float horizon=h*.60f, sx=w*sun, sy=h*.388f, r=scale*51;
        Random rng = new Random(298);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0,0,0,horizon,new int[]{colors[0],colors[1],colors[2]},new float[]{0,.56f,.95f},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,horizon+2,p);
        p.setShader(null);
        for(int i=0; i<130; i++) {
            p.setColor(Color.argb(55+rng.nextInt(140),245,249,255));
            c.drawCircle(w*rng.nextFloat(),h*(.01f+.39f*rng.nextFloat()),scale*(.24f+.62f*rng.nextFloat()),p);
        }
        p.setColor(Color.WHITE);
        p.setShader(new RadialGradient(sx,sy,r*3.7f,colors[3]&0xbfffffff,colors[3]&0x00ffffff,Shader.TileMode.CLAMP));
        c.drawCircle(sx,sy,r*3.7f,p);
        p.setShader(null);
        p.setColor(colors[3]); c.drawCircle(sx,sy,r,p);
        p.setColor(0x32ffffff); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(scale*.65f);
        c.drawCircle(sx,sy,r*1.16f,p); c.drawCircle(sx,sy,r*1.32f,p);
        p.setStyle(Paint.Style.FILL);
        for(int i=0;i<18;i++){
            float x=rng.nextFloat()*w,y=h*(.32f+.13f*rng.nextFloat());
            p.setColor(0x27fff5e6);
            c.drawOval(x-40*scale,y,x+scale*(60+80*rng.nextFloat()),y+scale*(.75f+1.8f*rng.nextFloat()),p);
        }
        for(int layer=0;layer<4;layer++) {
            Path ridge=new Path(); ridge.moveTo(0,horizon+1);
            float phase=layer*1.69f;
            float last=0;
            for(int i=0;i<=420;i++) {
                float u=i/420f;
                float envelope=(float)Math.pow(Math.abs(u-.52)*1.85,1.3);
                float center=.483f+layer*.035f;
                last=.87f*last+(rng.nextFloat()-.5f)*.0055f;
                float shape=(float)(.026*Math.sin(8*u+phase)+.015*Math.sin(21*u-phase)+.007*Math.cos(47*u+phase));
                float y=Math.min(horizon+1,h*(center-envelope*.094f+shape+last));
                float x=w*u;
                ridge.lineTo(x,y);
                if (layer>=2 && i%2==0 && y<horizon-10*scale) {
                    float tree=scale*(1.5f+rng.nextFloat()*(layer==3?14:5));
                    ridge.lineTo(x+.3f*scale,y-tree);
                    ridge.lineTo(x+1.8f*scale,y+2*scale);
                }
            }
            ridge.lineTo(w,horizon+1); ridge.close();
            p.setColor(colors[4+layer]); c.drawPath(ridge,p);
        }
        p.setColor(Color.WHITE);
        p.setShader(new LinearGradient(0,horizon,0,h,new int[]{colors[2],colors[8],colors[7]},new float[]{0,.32f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,horizon,w,h,p); p.setShader(null);
        for(int i=0;i<340;i++) {
            float t=rng.nextFloat(),y=horizon+(h-horizon)*t;
            float x=sx+(float)rng.nextGaussian()*w*(.024f+.118f*t);
            float len=scale*(2+rng.nextFloat()*24)*(1f+2*t);
            p.setColor(rng.nextBoolean()?colors[3]:colors[9]);
            p.setAlpha((int)((.98f-t*.83f)*rng.nextInt(225)));
            c.drawOval(x-len,y,x+len,y+scale*(.4f+t*3),p);
        }
        // Ribbons cross the nav strip so both edge distortion and the moving lens are visible.
        for(int i=0;i<10;i++) {
            float y=horizon+(h-horizon)*(.25f+.083f*i);
            float a=(i%2==0?1:-1)*h*.082f;
            Path path=new Path(); path.moveTo(-w*.06f,y+a);
            path.cubicTo(w*.24f,y-a*2.2f,w*.62f,y+1.8f*a,w*1.07f,y-a);
            path.lineTo(w*1.1f,h*1.3f);path.lineTo(-w*.1f,h*1.3f);path.close();
            int tone=i%3==1?colors[9]:i%3==2?colors[7]:colors[8];
            p.setColor(tone); p.setAlpha(i%3==1?144:196); c.drawPath(path,p);
            p.setColor(colors[3]);p.setAlpha(90);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(scale);
            c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        }
        p.setAlpha(255);
    }
}

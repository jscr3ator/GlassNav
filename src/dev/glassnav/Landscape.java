package dev.glassnav;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** A soft color-field scene. All of its pixels come from the same RenderNode as the lens. */
final class Landscape extends View implements Glass.Backdrop {
    // Four base gradient stops followed by five translucent orb colours.
    private static final int[][] PALETTES = {
        {0xff172348,0xff4b3c78,0xffc67888,0xff4d2d58,0xa8ffd6b0,0xdbffc17d,0xc2ff7e6b,0xb8b95c98,0x4dffe2b8},
        {0xff04263f,0xff0a546d,0xff188b98,0xff073953,0x8c8df0e4,0xd135d2c6,0xc712b6b7,0xad79f2d0,0x3db8fff0},
        {0xff1b143e,0xff48225f,0xff90376e,0xff2c1646,0x8cc57aae,0xe0ff8b4c,0xbd6b3bc4,0xb8f25d70,0x4dffb27a},
        {0xff050b20,0xff101b4a,0xff202d73,0xff070e25,0x856879ec,0xd1334fc8,0x9e5736b8,0x8c2782c2,0x387a8bf0}
    };
    // Orb centre x/y and radius x/y, each relative to the view size.
    private static final float[] ORBS = {
        .67f,.25f,.65f,.29f, .85f,.50f,.77f,.35f, .13f,.85f,.86f,.31f,
        .92f,.94f,.66f,.25f, .43f,.67f,.95f,.12f
    };
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RenderNode scene = new RenderNode("GlassNav.Preview");
    private ValueAnimator transition;
    private final int[] colors;
    private boolean changed = true;
    private int selected;
    Landscape(Context context, int index) {
        super(context);
        selected=index;
        colors=PALETTES[index].clone();
        p.setDither(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override public RenderNode layer() { return scene; }

    void change(int index) {
        if (index == selected) return;
        if (transition != null) transition.cancel();
        selected=index;
        int[] from=colors.clone();
        ArgbEvaluator mixer=new ArgbEvaluator();
        transition=ValueAnimator.ofFloat(0f,1f);
        transition.setDuration(520);
        transition.addUpdateListener(a -> {
            float t=(float)a.getAnimatedValue();
            for (int i=0;i<colors.length;i++) colors[i]=(Integer)mixer.evaluate(t,from[i],PALETTES[index][i]);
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
        float w=getWidth(), h=getHeight();
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        p.setShader(new LinearGradient(0,0,0,h,
                new int[]{colors[0],colors[1],colors[2],colors[3]},
                new float[]{0,.34f,.68f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);
        // Huge, soft elliptical glows act as a calm mesh gradient behind the glass.
        for (int i=0;i<5;i++) {
            int color=colors[4+i];
            p.setShader(new RadialGradient(0,0,1,
                    new int[]{color,alpha(color,.68f),alpha(color,.22f),color&0x00ffffff},
                    new float[]{0,.34f,.68f,1},Shader.TileMode.CLAMP));
            int save=c.save();
            c.translate(w*ORBS[i*4],h*ORBS[i*4+1]);
            c.scale(w*ORBS[i*4+2],h*ORBS[i*4+3]);
            c.drawCircle(0,0,1,p);
            c.restoreToCount(save);
        }
        p.setShader(new LinearGradient(0,0,0,h,
                new int[]{0x5702040d,0x0002040d,0x00000000,0x3d000000},
                new float[]{0,.30f,.72f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);
        p.setShader(null);
    }

    private static int alpha(int color,float f) {
        return (color & 0x00ffffff) | (Math.round((color>>>24)*f)<<24);
    }
}

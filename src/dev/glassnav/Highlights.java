package dev.glassnav;

import android.graphics.*;
import android.view.ViewGroup;

/** Native-resolution specular edges. Only the lifted selection can leave the panel. */
final class Highlights {
    final RectF panel=new RectF(), bubble=new RectF();
    final float dp,slot;
    float panelCorner,lensScale,liftRadius,liftY,offset,stretch;
    float bubbleCorner,liftShift;
    private Artwork measured;
    private Fit fit;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader baseGlint, bubbleGlint, light;
    private final Matrix matrix=new Matrix();
    private final Path liftedClip=new Path();
    private final boolean dark, roomForLift;
    private final float width;
    private RenderNode fill, lift;
    private int shadowPad;
    private float fillWidth,fillHeight;
    private int selectionColor;
    boolean nativeAccent;
    private float rest, minHeight, flow;
    private float halfBase,leftLimit,rightLimit,bottomLimit;

    Highlights(Detector.Target target,float dp,boolean dark,Indicators indicators) {
        this.dp=dp;
        this.dark=dark;
        roomForLift=target.roomForLift();
        width=target.area.width();
        slot=Math.min(width/target.centers.length,124*dp);
        // Broad reflections along the two lit arcs, tapering away on the other two.
        int low=dark ? 0x2bffffff : 0x00ffffff;
        baseGlint=new SweepGradient(0,0,new int[]{0xffffffff,0xb8ffffff,0x8fffffff,low,
                low,0x89ffffff,0xe6ffffff,0xffffffff,0xccffffff,0x8fffffff,
                low,low,0xa3ffffff,0xf0ffffff,0xffffffff},
                new float[]{0,.125f,.167f,.206f,.261f,.30f,.375f,.50f,.625f,.667f,.706f,.761f,.8f,.875f,1});
        bubbleGlint=glint();
        light=new RadialGradient(0,0,slot*.92f,0x44ffffff,0x00ffffff,Shader.TileMode.CLAMP);
        Artwork initial=new Artwork(target,dp,slot);
        if (!target.virtual()) indicators.planLabels(target,initial.art,dp);
        update(target,initial);
    }

    boolean refit(Detector.Target target,boolean switched) {
        Artwork next=new Artwork(target,dp,slot);
        if ((!next.art.grew(measured.art,switched) || fit.covers(next.art))
                && (nativeAccent || Indicators.nativeAccent(target)==0)) return false;
        release();
        lift=fill=null;
        update(target,next);
        return true;
    }

    private void update(Detector.Target target,Artwork next) {
        measured=next;
        android.graphics.Rect window=Detector.bounds(target.host.getRootView());
        leftLimit=window.left-target.area.left+2*dp;
        rightLimit=window.right-target.area.left-2*dp;
        android.view.WindowInsets bars=target.host.getRootWindowInsets();
        int inset=bars==null ? 0 : bars.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        bottomLimit=window.bottom-target.area.top-Math.max(2*dp,inset-4*dp);
        float w=target.area.width(),h=target.area.height();
        float cy=h*.5f,margin=measured.margin,halfH=0;
        Fit.Box all=measured.art.all();
        if (all!=null) {
            if (all.cy()>2*dp && all.cy()<h-2*dp) cy=all.cy();
            halfH=Math.max(cy-all.top,all.bottom-cy);
        }
        float full=Math.min(h*.5f-dp,h>72*dp ? 36*dp : 32*dp);
        float radius=full;
        if (cy!=h*.5f) {
            // Shrink toward the artwork before moving off it.
            float need=Math.min(full,Math.max(16*dp,halfH+dp));
            radius=Math.max(need,Math.min(full,Math.min(cy,h-cy)-dp));
            cy=Math.max(radius+dp,Math.min(h-radius-dp,cy));
        }
        liftRadius=radius;
        liftY=cy;
        // Keep the text magnification independent of the refraction behind it.
        lensScale=measured.crowded ? .35f : Math.min(1f,Math.max(.35f,(radius/dp-19f)/10f));
        fitEnds(target);
        minHeight=Math.min(radius-dp,halfH+3*dp);
        rest=Math.max(radius-Math.min(4*dp,radius*.125f),minHeight);
        float r=Math.min(Math.max(halfBase,minHeight),Math.min(rest,radius-1.5f*dp));
        Fit.Box base=new Fit.Box(margin,cy-radius,w-margin,cy+radius,radius);
        Fit.Box initial=new Fit.Box(-halfBase,cy-r,halfBase,cy+r,Math.min(halfBase,r));
        // The row may already exclude the system bar. Only the lifted lens
        // needs the extra gesture limit below.
        fit=new Fit(w,h,dp,measured.fullWidth,target.centers,measured.art,
                leftLimit,rightLimit,h,base,initial);
        Fit.Box p=fit.panel;
        panel.set(p.left,p.top,p.right,p.bottom);
        panelCorner=p.corner;
        android.util.Log.i("GlassNav","fit panel="+fit.panelOption+" pill="+fit.pillOption);
        int accent=Indicators.nativeAccent(target);
        nativeAccent=accent!=0;
        // A white selection washes out a dim accent in dark themes. Keep the
        // app's original glyphs and change only the glass behind them.
        selectionColor=!dark ? 0x13000000 :
                nativeAccent && Color.luminance(accent)<.38f ? 0x82000000 : 0x1bffffff;
        cacheShadow();
    }

    private static final class Artwork {
        final boolean[] wide;
        final Fit.Artwork art=new Fit.Artwork();
        final boolean fullWidth;
        final float margin;
        boolean crowded;

        Artwork(Detector.Target target,float dp,float slot) {
            int n=target.centers.length;
            float w=target.area.width();
            wide=new boolean[n];
            if (!target.virtual()) measure(target,slot,dp);
            Fit.Box all=art.all();
            float halfW=all==null ? 0 : Math.max(-all.left,all.right);
            float space=Math.min(target.centers[0],w-target.centers[n-1]);
            fullWidth=Fit.fullWidth(w,target.host.getRootView().getWidth());
            margin=fullWidth ? Math.max(6*dp,Math.min(12*dp,space-Math.max(37*dp,halfW+12*dp))) : 4*dp;
        }

        private static Fit.Box local(Rect r,Rect button,Rect area) {
            if (r.isEmpty() || !r.intersect(button) || !r.intersect(area)) return null;
            r.offset(-area.left,-area.top);
            return new Fit.Box(r.left,r.top,r.right,r.bottom);
        }

        private void measure(Detector.Target target,float slot,float dp) {
            Matrix matrix=new Matrix();
            Rect icon=new Rect(),label=new Rect();
            ViewGroup active=target.current<0 ? null : Indicators.materialLabels(target.buttons[target.current]);
            boolean shifting=false, labeled=false;
            if (target.area.height()<=70*dp) {
                for (android.view.View b:target.buttons) {
                    ViewGroup group=Indicators.materialLabels(b);
                    if (group==null) continue;
                    if (group.getHeight()==0 || !group.isShown() || !Indicators.visibleLabel(group)) shifting=true;
                    else labeled=true;
                }
            }
            for (int i=0;i<wide.length;i++) {
                icon.setEmpty();
                label.setEmpty();
                android.view.View button=target.buttons[i];
                try {
                    wide[i]=Indicators.artwork(button,0,icon,label,matrix,Math.min(slot,button.getWidth())*.73f);
                    crowded|=wide[i];
                    // Shifting Material bars remove bottom padding from hidden
                    // labels. Measure their full width at the selected baseline.
                    if (active!=null && i!=target.current && !label.isEmpty()) {
                        ViewGroup group=Indicators.materialLabels(button);
                        if (group!=null && group.getBottom()==active.getBottom()
                                && group.getHeight()>0 && group.getPaddingBottom()==0
                                && group.getTop()>active.getTop() && active.getPaddingBottom()>0
                                && !Indicators.visibleLabel(group) && Indicators.visibleLabel(active))
                            label.offset(0,active.getTop()-group.getTop());
                    }
                    Rect bounds=Detector.bounds(button);
                    // Some Material versions first lay out the label at the
                    // icon's resting position, then lower it on selection.
                    if (shifting && labeled) {
                        int reach=Math.round(Math.min(slot,button.getWidth())*.34f);
                        int base=target.area.bottom-Math.round(7*dp);
                        label.union(bounds.centerX()-reach,base-Math.round(11*dp),bounds.centerX()+reach,base);
                    }
                    art.add(target.centers[i],local(icon,bounds,target.area),local(label,bounds,target.area));
                } catch (RuntimeException ignored) {}
            }
        }
    }

    boolean wide(int i) { return measured.wide[i]; }

    float overhang(int height) {
        return roomForLift ? Math.max(dp,rest*1.5f+dp-height*.5f) : 17*dp;
    }

    // Reflow can change end-slot widths without resizing the bar.
    void fitEnds(Detector.Target target) {
        int n=target.centers.length;
        float margin=measured.margin,w=target.area.width();
        float room=Math.min(target.centers[0]-margin,w-margin-target.centers[n-1])-1.5f*dp;
        halfBase=Math.min(Math.min((w-2*margin-3*dp)/(2*n),slot*.5f),Math.max(1,room));
    }

    private static Shader glint() {
        return new SweepGradient(0,0,new int[]{0xffffffff,0x1fffffff,0x62ffffff,0x12ffffff,
                0xffffffff,0x24ffffff,0x96ffffff,0x1affffff,0xffffffff},
                new float[]{0,.085f,.23f,.395f,.5f,.61f,.77f,.9f,1});
    }

    void shift(int dx,int dy) {
        leftLimit-=dx;
        rightLimit-=dx;
        bottomLimit-=dy;
    }

    void place(PillMotion m) {
        float depth=m.elevation();
        if (depth<=.008f) depth=0; // Same resting threshold as the cached fill.
        flow=m.flow();
        float widthAtTab=fit.restHalf(m.x);
        float half=Math.max(Math.min(halfBase,fit.pill.halfHeight()*1.42f),widthAtTab)*m.scaleX;
        half=Math.min(half,slot*(.65f+.20f*Math.abs(flow)));
        float r=Math.min(Math.max(half,minHeight),rest*m.scaleY);
        float cx=m.x;
        offset=fit.offset(m.offset());
        stretch=fit.stretch(width,offset,depth);
        float left=leftLimit-offset,right=rightLimit-offset;
        float room=Math.min(cx-left,right-cx);
        if (half>room) {
            half=Math.max(Math.min(half,r),room+(half-room)*.45f);
            if (room>=1) half=room+(half-room)*depth;
            cx=Math.max(left+half,Math.min(right-half,cx));
        }
        float cy=liftY;
        // Leave space for the gesture indicator without moving the touch targets.
        cy-=Math.min(13*dp,Math.max(0,cy+r-bottomLimit))*depth;
        // A mini-player can touch the top edge of the tab strip. Keep
        // the lens below it and let the spring stretch horizontally.
        if (!roomForLift) {
            r=Math.min(r,Math.max(rest,(bottomLimit-dp)*.5f));
            cy=Math.max(cy,r+dp);
        }
        liftShift=cy-liftY;
        // Keep wide captions inside the raised lens too. A fully circular
        // end would slice the first and last letters during magnification.
        float corner=Math.min(half,r);
        if (measured.crowded) corner=Math.min(corner,Math.max(r*.94f,fit.pill.corner));
        // At full lift use the original lens, including its gesture limits.
        if (depth<1) {
            Fit.Box b=fit.pill;
            float x=fit.restX(m.x);
            cx=x+(cx-x)*depth;
            cy=b.cy()+(cy-b.cy())*depth;
            half=widthAtTab+(half-widthAtTab)*depth;
            r=b.halfHeight()+(r-b.halfHeight())*depth;
            corner=b.corner+(corner-b.corner)*depth;
        }
        bubbleCorner=corner;
        bubble.set(cx-half,cy-r,cx+half,cy+r);
    }

    // A soft shadow that fits inside the host's bounds, so it never ends in a
    // clipped line. It is rasterized once and reused under every transform.
    private void cacheShadow() {
        float room=Math.min(fit.verticalGap,panel.left);
        float blur=Math.min(9*dp,room*.73f), drop=Math.min(2.5f*dp,blur*.32f);
        if (blur<dp) return;
        int pad=shadowPad=(int)Math.ceil(blur+drop+dp);
        lift=new RenderNode("GlassNav.Lift");
        lift.setUseCompositingLayer(true,null);
        lift.setPosition(0,0,(int)Math.ceil(panel.width())+2*pad,(int)Math.ceil(panel.height())+2*pad);
        RecordingCanvas r=lift.beginRecording();
        try {
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(dark ? 0xff1b1b1d : 0xfff6f6f8);
            p.setShadowLayer(blur,0,drop,dark ? 0x61000000 : 0x26000000);
            float inset=.5f*dp;
            r.drawRoundRect(pad+inset,pad+inset,pad+panel.width()-inset,pad+panel.height()-inset,
                    panelCorner-inset,panelCorner-inset,p);
        } finally { lift.endRecording(); }
    }

    void shadow(Canvas c,boolean solid) {
        if (!solid || lift==null || !lift.hasDisplayList() || !c.isHardwareAccelerated()) return;
        int saved=c.save();
        c.translate(panel.left-shadowPad,panel.top-shadowPad);
        c.drawRenderNode(lift);
        c.restoreToCount(saved);
    }

    private void edge(Canvas c,RectF shape,float r,Shader shader,float rotation,float amount) {
        matrix.setRotate(rotation);
        matrix.postScale(shape.width()*.5f,shape.height()*.5f);
        matrix.postTranslate(shape.centerX(),shape.centerY());
        shader.setLocalMatrix(matrix);
        ink.setStyle(Paint.Style.STROKE);
        ink.setShader(shader);
        ink.setStrokeWidth(Math.max(1,shape==bubble ? 1.05f*dp : Math.min(1.16f*dp,shape.height()*.016f)));
        ink.setAlpha(Math.round(230*amount));
        c.drawRoundRect(shape,r,r,ink);
        ink.setShader(null);
    }

    // At rest, let the app supply its own active color. The cached fill
    // shares a shader with the raised artwork on the first tap or drag.
    void cacheFill(Lens lens) {
        fill=new RenderNode("GlassNav.Fill");
        fillWidth=bubble.width();
        fillHeight=bubble.height();
        fill.setPosition(0,0,(int)Math.ceil(fillWidth),(int)Math.ceil(fillHeight));
        fill.setRenderEffect(lens.clip(fillWidth,fillHeight,bubbleCorner,0));
        RecordingCanvas canvas=fill.beginRecording();
        try { canvas.drawColor(selectionColor); }
        finally { fill.endRecording(); }
    }

    void release() {
        if (fill!=null) fill.discardDisplayList();
        if (lift!=null) lift.discardDisplayList();
    }

    // Let the background come through on lift. Leave a little backing for dim accents.
    int selectionTint(float pressure) {
        int alpha=Color.alpha(selectionColor);
        return (Math.round(alpha-Math.min(alpha,62)*pressure)<<24) | (selectionColor&0xffffff);
    }

    void finish(Canvas c,boolean selected,float pressure,float angle,boolean composed) {
        // Keep specular light on the rim, clear of the app's artwork.
        boolean raised=composed && pressure>.008f;
        if (raised) {
            c.save();
            liftedClip.rewind();
            liftedClip.addRoundRect(bubble,bubbleCorner,bubbleCorner,Path.Direction.CW);
            c.clipOutPath(liftedClip);
        }
        edge(c,panel,panelCorner,baseGlint,angle+45+12*flow,dark ? .44f :
                composed && panel.height()<=52*dp ? .56f : 1f);
        if (raised) c.restore();
        if (!selected || composed) return;
        if (fill!=null && pressure<=.008f && Math.abs(bubble.width()-fillWidth)<.001f
                && c.isHardwareAccelerated() && fill.hasDisplayList()) {
            int restore=c.save();
            c.translate(bubble.left,bubble.top);
            c.scale(bubble.width()/fillWidth,bubble.height()/fillHeight);
            c.drawRenderNode(fill);
            c.restoreToCount(restore);
            return;
        }
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(selectionTint(pressure));
        c.drawRoundRect(bubble,bubbleCorner,bubbleCorner,ink);
        if (pressure<=.008f) return;
        matrix.setTranslate(bubble.centerX()+flow*slot*.22f,bubble.centerY());
        light.setLocalMatrix(matrix);
        ink.setShader(light);
        ink.setAlpha(Math.round((dark ? 105 : 165)*pressure));
        c.drawRoundRect(panel,panelCorner,panelCorner,ink);
        ink.setShader(null);
    }

    void raised(Canvas c,float pressure,float angle) {
        edge(c,bubble,bubbleCorner,bubbleGlint,angle+33+56*flow,pressure);
    }
}

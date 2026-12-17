package dev.glassnav;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.hardware.*;
import android.util.Log;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Field;

final class Glass extends Drawable implements Choreographer.FrameCallback {
    interface Backdrop { RenderNode layer(); }
    private static final Field RENDER_NODE = renderField();
    private static Field renderField() {
        try {
            Field field = View.class.getDeclaredField("mRenderNode");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }

    private final View bar;
    private final ViewGroup parent;
    private View source, behind;
    private final ViewGroup siblings;
    private View[] pages;
    private int sampleX, sampleY;
    private View underlay;
    private RenderNode underlayNode;
    private final RenderNode strip;
    private final RenderNode backdrop;
    private final RenderNode colors;
    private final android.view.ViewParent originalParent;
    private Drawable original;
    private RenderNode layer;
    private final RenderNode lensInput, filtered;
    private final RenderNode image = new RenderNode("GlassNav.Body");
    private final Lens lens;
    private final Highlights edges;
    private final Indicators indicators = new Indicators();
    private final boolean virtual, dark, full, painted;
    private final int w, h, topStrip, paper;
    private final float dp, sx, sy;
    private final Paint fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect relative = new Rect();
    private final int[] xy = new int[2];
    private final PillMotion motion;
    private final ViewGroup container;
    private final Raised raised;
    private final Tilt tilt = new Tilt();
    private final int[] local=new int[2];
    private final Choreographer choreographer = Choreographer.getInstance();
    private boolean shown, closed, failed, scheduled, dragging, reflected, edgeSample;
    private float pressCenter;
    private int pressedSlot, lastDestination=-1;
    private final boolean musicRow;
    private boolean video;
    private int remaining;
    private boolean axisDecided;
    private int focused=-1, marked=-1;
    // One faint lifted frame after attach allocates the lens layers and
    // builds the shader pipeline before the first real tap needs them.
    private static final float GHOST=.012f;
    private float ghost;
    private final Choreographer.FrameCallback warmer=new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameNanos) {
            if (closed || failed || motion.touching || motion.elevation()>.008f) { ghost=0; return; }
            if (ghost==0) {
                if (!shown || !raised.readable() || !bar.isShown()) return;
                ghost=GHOST;
                raised.show();
                raised.invalidateSelf();
                invalidateSelf();
                choreographer.postFrameCallback(this);
                return;
            }
            ghost=0;
            settleRaised();
            invalidateSelf();
        }
    };

    Glass(Detector.Target t) {
        bar = t.host;
        musicRow=t.musicRow;
        virtual = t.virtual();
        parent = (ViewGroup)(virtual ? bar.getParent() : bar);
        ViewGroup seat=(ViewGroup)bar.getParent();
        // A small ComposeView or FrameLayout would crop the lifted lens.
        while (seat.getParent() instanceof ViewGroup) {
            seat.getLocationOnScreen(xy);
            int spill=t.area.height()/5;
            if (xy[1]<=t.area.top-spill && xy[1]+seat.getHeight()>=t.area.bottom+spill) break;
            seat=(ViewGroup)seat.getParent();
        }
        container=seat;
        original = bar.getBackground();
        dp = bar.getResources().getDisplayMetrics().density;
        dark = Indicators.dark(t, original);
        w = t.area.width(); h = t.area.height();
        edges = new Highlights(t,dp,dark,indicators);
        // Transparent parts of a layout show the window behind them. Use its
        // real color, so the glass and the page around it match the app.
        int window=Indicators.opaqueFill(bar.getRootView().getBackground());
        boolean fits=(window>>>24)==255 && (android.graphics.Color.luminance(window)<.38f)==dark;
        paper=fits ? window : dark ? 0xff171717 : 0xfff4f4f4;
        full=virtual && bar.getHeight()>2*h;
        behind = findSource(t);
        siblings = (ViewGroup)(behind!=null ? behind : bar).getParent();
        if (!full || behind!=null) pagesChanged();
        source = virtual ? bar : behind;
        underlay = virtual && behind!=null && Detector.bounds(behind).contains(t.area)
                && !isAncestor(behind,parent) ? behind : null;
        underlayNode = node(underlay);
        backdrop = underlayNode==null ? null : new RenderNode("GlassNav.Underlay");
        // A single Compose layer has no separate feed. Filter a two-dimensional
        // patch above the tabs, staying below the transport controls on players.
        strip=full && underlayNode==null ? new RenderNode("GlassNav.Tabs") : null;
        int band=Math.min(h,Math.round((t.playerTabs() ? 8 : 40)*dp));
        if (strip!=null) {
            strip.setPosition(0,0,w,h+band);
            strip.setUseCompositingLayer(true,null);
        }
        originalParent=bar.getParent();
        layer = node(source);
        if (virtual && layer == null) throw new IllegalStateException("No virtual tab layer");

        // Compose supplies the icons and glass in one texture. Keep ordinary phone
        // rows at pixel size and bound the cost of very large windows.
        float factor = virtual ? Math.max(1f,(float)Math.sqrt(w*(float)h/(1440*270)))
                               : Math.max(1.65f,dp*1.32f);
        int rw = Math.round(w/factor), rh = Math.round(h/factor);
        sx = rw/(float)w; sy = rh/(float)h;
        // Reserve enough space for the spring's overshoot and up to 13 dp of
        // upward travel. A direct backdrop still needs its original input strip.
        float overhang=virtual ? edges.overhang(h) : 0;
        topStrip = virtual ? Math.round((underlayNode!=null ? Math.min(28*dp,h*.66f)
                                                       : overhang+13*dp)*sy) : 0;
        colors=backdrop==null && strip==null ? null : new RenderNode("GlassNav.Colors");
        if (colors!=null) {
            float scale=strip==null ? topStrip/(float)h : Math.min(.5f,.8f/dp);
            colors.setPosition(0,0,Math.round(w*scale),strip==null ? topStrip : Math.round(band*scale));
            float sigma=(strip==null ? 4 : 8)*dp*scale;
            colors.setRenderEffect(RenderEffect.createBlurEffect(sigma,sigma,
                    strip==null ? Shader.TileMode.CLAMP : Shader.TileMode.MIRROR));
        }
        // Leave room below the original bar for a lifted Compose lens.
        image.setPosition(0,0,rw,rh+topStrip+Math.round(overhang*sy));
        boolean direct=virtual ? underlayNode!=null : source!=null && Detector.bounds(source).bottom>=t.area.bottom;
        shown = t.current >= 0;
        motion = new PillMotion(shown ? t.centers[t.current] : w*.5f);
        edges.place(motion);
        // A floating Compose bar already has its own corners and shadow.
        boolean surround=virtual && full && !direct && h>58*dp && Fit.fullWidth(w,bar.getRootView().getWidth());
        lens = new Lens(rw,rh,sx,sy,edges,dark,topStrip,direct,surround,t);
        image.setRenderEffect(lens.panel);
        // Flatten the filtered strip once at its small native texture size.
        // Moving the crop over the filter itself can stall RenderThread when
        // the crop crosses a panel edge. The input stays live as the feed moves.
        filtered=virtual ? null : new RenderNode("GlassNav.Filtered");
        lensInput=virtual ? image : new RenderNode("GlassNav.LensInput");
        if (!virtual) {
            lensInput.setPosition(0,0,rw,rh);
            filtered.setPosition(0,0,rw,rh);
            filtered.setUseCompositingLayer(true,null);
            lensInput.setRenderEffect(lens.inner);
            lensInput.setUseCompositingLayer(true,null);
        }
        raised=new Raised(t);
        if (!raised.owned && edges.nativeAccent) edges.cacheFill(lens);
        painted=!virtual && raised.wrapTabs();
        if (painted) raised.sizeTabs();
        setZone(t);
        checkVideo();
        reposition(t);
    }

    private void setZone(Detector.Target t) {
        int margin=Math.round(28*dp);
        zone.set(t.area.left,t.area.top-margin,t.area.right,t.area.bottom+margin);
        if (!virtual && source!=null) {
            int end=Detector.bounds(source).bottom;
            if (end<t.area.bottom) zone.top=Math.min(zone.top,Math.min(end,t.area.top)-Math.round(52*dp));
        }
    }

    private static boolean isAncestor(View possible,View view) {
        for (View v=view; v!=null; v=v.getParent() instanceof View ? (View)v.getParent() : null)
            if (v==possible) return true;
        return false;
    }

    private static RenderNode node(View view) {
        if (view instanceof Backdrop) return ((Backdrop)view).layer();
        if (view != null && RENDER_NODE != null) {
            try { return (RenderNode)RENDER_NODE.get(view); }
            catch (IllegalAccessException ignored) {}
        }
        return null;
    }

    void attach(Detector.Target target) {
        if (virtual) parent.getOverlay().add(this);
        else {
            bar.setBackground(painted ? null : this);
            if (painted) bar.getOverlay().add(this);
            // Keep the host's Z order. Elevation controls stacking as well as shadow.
            indicators.install(target);
            if (shown) raised.rest();
            bar.getViewTreeObserver().addOnScrollChangedListener(scrolled);
        }
        choreographer.postFrameCallbackDelayed(warmer,450);
        Log.i("GlassNav",(virtual ? "virtual" : "native") + " / " +
                (video ? "video" : layer == null ? "tint" : reflected ? "edge" : "backdrop") + " / " + w + "x" + h);
    }

    int left() { return relative.left; }
    int top() { return relative.top; }
    boolean idle() { return !scheduled && !motion.touching && ghost==0; }

    boolean refit(Detector.Target t,boolean switched) {
        if (!edges.refit(t,switched)) return false;
        edges.place(motion);
        lens.refit(edges);
        image.setRenderEffect(lens.panel);
        lensInput.setRenderEffect(lens.inner);
        if (!raised.owned && edges.nativeAccent) edges.cacheFill(lens);
        invalidateSelf();
        return true;
    }

    // An empty player container can sit over the feed until playback starts.
    private static boolean emptyFrame(View v) {
        if (v.getClass()!=android.widget.FrameLayout.class || ((ViewGroup)v).getChildCount()!=0
                || v.getForeground()!=null || v.isClickable() || v.isFocusable()) return false;
        Drawable bg=v.getBackground();
        return bg==null || (bg instanceof android.graphics.drawable.ColorDrawable color
                && !bg.isStateful() && Color.alpha(color.getColor())==0);
    }

    // Retained pages can become visible without a layout pass. Cache only
    // direct siblings, in draw order, and ignore changes in nonzero opacity.
    private boolean pagesChanged() {
        int n=Math.min(100,siblings.getChildCount());
        boolean changed=pages==null || pages.length!=n;
        if (changed) pages=new View[n];
        for (int i=0;i<n;i++) {
            View child=siblings.getChildAt(i);
            View visible=child.getVisibility()==View.VISIBLE && child.getAlpha()>0
                    && (virtual || !emptyFrame(child)) ? child : null;
            if (pages[i]!=visible) {
                pages[i]=visible;
                changed=true;
            }
        }
        return changed;
    }

    // Switching fragments can replace the entire feed underneath an unchanged
    // bar. Retarget its display list without dropping the gesture or springs.
    private boolean changePage(Detector.Target target) {
        View next=findSource(target);
        if (next==behind) return true;
        if (next==null || next.getParent()!=siblings || isAncestor(next,bar)) return false;
        RenderNode input=node(next);
        if (input==null) return false;
        if (virtual) {
            if (underlayNode==null || !Detector.bounds(next).contains(target.area)) return false;
            underlay=next;
            underlayNode=input;
        } else {
            if (layer==null || raised.owned!=(next instanceof Backdrop)
                    || reflected!=(Detector.bounds(next).bottom<target.area.bottom)) return false;
            source=next;
            layer=input;
        }
        behind=next;
        setZone(target);
        image.discardDisplayList();
        if (raised.seat!=null) raised.invalidateSelf();
        return true;
    }

    // Changes outside a tab strip only require a new renderer if they
    // change which page supplies the full-screen host's backdrop.
    boolean sourceChanged(Detector.Target target) {
        return full && findSource(target)!=behind;
    }

    // A SurfaceView punches a transparent hole in its window. Replaying its
    // parent inside a transformed lens can move that hole over other tabs.
    // Only a surface overlapping the sampled zone matters. Follow just the
    // branches that overlap it, so a long feed stays cheap to inspect.
    private final Rect zone=new Rect();
    private long videoChecked;
    private boolean videoQueued;
    private final Runnable recheckVideo=() -> { videoQueued=false; if (!closed) checkVideo(); };
    // Scrolling moves a video under the bar without a layout pass.
    private final android.view.ViewTreeObserver.OnScrollChangedListener scrolled=() -> {
        if (closed || Glass.this.virtual) return;
        if (SystemClock.uptimeMillis()-videoChecked>=100) checkVideo();
        else if (!videoQueued) { videoQueued=true; Glass.this.bar.postDelayed(recheckVideo,100); }
    };

    private boolean externalSurface(View v,float x,float y,int depth) {
        if (v.getVisibility()!=View.VISIBLE) return false;
        if (x>=zone.right || y>=zone.bottom || x+v.getWidth()<=zone.left || y+v.getHeight()<=zone.top) return false;
        if (--remaining<0 || depth>32) return true;
        if (v instanceof android.view.SurfaceView) return true;
        if (v instanceof ViewGroup group) {
            float ox=x-group.getScrollX(), oy=y-group.getScrollY();
            for (int i=group.getChildCount()-1;i>=0;i--) {
                View c=group.getChildAt(i);
                if (externalSurface(c,ox+c.getLeft()+c.getTranslationX(),oy+c.getTop()+c.getTranslationY(),depth+1)) return true;
            }
        }
        return false;
    }

    private void checkVideo() {
        if (virtual || source==null || layer==null || raised.owned) return;
        videoChecked=SystemClock.uptimeMillis();
        remaining=256;
        source.getLocationOnScreen(xy);
        boolean next=externalSurface(source,xy[0],xy[1],0);
        if (next==video) return;
        video=next;
        Log.i("GlassNav",video ? "video under bar" : "video cleared");
        // Replace both references to the old backdrop before it is drawn.
        // A scroll can flip this after pre-draw, so record in place.
        if (last!=null && !relative.isEmpty()) recordAll(last);
        else {
            image.discardDisplayList();
            lensInput.discardDisplayList();
        }
        if (raised.seat!=null) raised.invalidateSelf();
        invalidateSelf();
    }

    boolean valid(Detector.Target target,boolean layout) {
        if (closed || failed || !bar.isAttachedToWindow() || !bar.isShown()
                || originalParent!=bar.getParent()) return false;
        boolean changed=pages!=null && pagesChanged();
        if ((changed || (full && layout && target.navigationOnly())) && !changePage(target)) return false;
        if (behind!=null && (!behind.isShown() || !behind.isAttachedToWindow()
                || behind.getParent()!=siblings || isAncestor(behind,bar))) return false;
        if (layout || changed) checkVideo();
        if (layout && painted) raised.sizeTabs();
        if (layout && !virtual && !painted) indicators.clearFill(target);
        // Some apps assign a fresh background on each navigation change. Reuse
        // the GPU nodes and restore the most recent drawable when we detach.
        if (!virtual && bar.getBackground()!=(painted ? null : this)) {
            original=bar.getBackground();
            bar.setBackground(painted ? null : this);
            if (reflected && !video) recordAll(target);
        }
        return true;
    }

    void pause() {
        if (motion.touching) release(true,null);
    }

    void close() {
        if (closed) return;
        closed = true;
        if (scheduled) choreographer.removeFrameCallback(this);
        choreographer.removeFrameCallback(warmer);
        bar.removeCallbacks(recheckVideo);
        android.view.ViewTreeObserver tree=bar.getViewTreeObserver();
        if (tree.isAlive()) tree.removeOnScrollChangedListener(scrolled);
        tilt.stop();
        edges.release();
        raised.hide();
        if (painted) for (RenderNode icon:raised.icons) icon.discardDisplayList();
        if (virtual) parent.getOverlay().remove(this);
        else {
            if (painted) bar.getOverlay().remove(this);
            if (bar.getBackground()==(painted ? null : this)) bar.setBackground(original);
            indicators.restore(bar);
        }
        image.discardDisplayList();
        if (!virtual) {
            filtered.discardDisplayList();
            lensInput.discardDisplayList();
        }
        if (strip!=null) strip.discardDisplayList();
        if (backdrop!=null) backdrop.discardDisplayList();
        if (colors!=null) colors.discardDisplayList();
    }

    // A decorative bottom fade can sit between the player and its feed.
    // Never look through a control, an opaque stop or a custom drawing view.
    private boolean bottomFade(View v) {
        if (v.getHeight()>4*h || v.isClickable() || v.isFocusable() || v.getForeground()!=null) return false;
        Drawable d=v.getBackground();
        if (v.getClass()==android.widget.ImageView.class && d==null) d=((android.widget.ImageView)v).getDrawable();
        else if (v.getClass()!=View.class) return false;
        if (!(d instanceof android.graphics.drawable.GradientDrawable gradient)) return false;
        int[] stops=gradient.getColors();
        if (stops==null || stops.length<2 || gradient.getOrientation()!=android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM) return false;
        for (int color:stops) if (Color.alpha(color)==255) return false;
        return true;
    }

    // Never draw the host or one of its ancestors into a native background.
    private View findSource(Detector.Target target) {
        // A provider that also owns page content must keep its own backdrop.
        if (full && !target.navigationOnly()) return null;
        Rect area=target.area;
        View branch = bar, edge = null;
        for (int depth=0; depth<6 && branch.getParent() instanceof ViewGroup; depth++) {
            ViewGroup parent = (ViewGroup)branch.getParent();
            int own = parent.indexOfChild(branch);
            if (full) {
                // Avoid sampling through an opaque window, a background, a
                // sibling stacked in front, or a partially overlapping page.
                if (branch.isOpaque() || branch.getBackground()!=null || branch.getAlpha()!=1f
                        || branch.getScaleX()!=1f || branch.getScaleY()!=1f || own<0 || own>100) return null;
                for (int i=own-1;i>=0;i--) {
                    View v=parent.getChildAt(i);
                    if (!v.isShown() || v.getAlpha()==0) continue;
                    return !(v instanceof android.view.SurfaceView) && v.getZ()<=branch.getZ()
                            && v.getAlpha()==1f && v.getScaleX()==1f && v.getScaleY()==1f
                            && Detector.bounds(v).contains(area) ? v : null;
                }
                branch=parent;
                continue;
            }
            // Spotify stacks a touch consumer and two fades between its
            // navigation host and the page. Leave those views in place.
            if (musicRow && virtual && own>0 && own<=100 && Indicators.id(branch).equals("navigation_bar")) {
                for (int i=own-1;i>=0;i--) {
                    View v=parent.getChildAt(i);
                    if (v instanceof ViewGroup && Indicators.id(v).equals("coordinator_layout")
                            && v.isShown() && v.getAlpha()==1f && v.getZ()<=branch.getZ()
                            && Detector.bounds(v).contains(area)) return v;
                }
            }
            View fade=null;
            for (int i=Math.min(100,parent.getChildCount())-1; i>=0; i--) {
                View v = parent.getChildAt(i);
                if (v==branch || !v.isShown() || v.getAlpha()==0 || v instanceof android.view.SurfaceView
                        || v.getWidth()<area.width()*.80f || v.getHeight()<area.height()) continue;
                Rect b = Detector.bounds(v);
                if (b.top>area.top || b.bottom<area.top-area.height()*.5f) continue;
                if (b.bottom>=area.bottom && (i<own || v.getZ()<branch.getZ())) {
                    if (!bottomFade(v)) return v;
                    if (fade==null) fade=v;
                }
                if (edge==null && (virtual ? b.bottom<=area.bottom
                        : b.bottom<area.bottom && !emptyFrame(v))) edge=v;
            }
            if (fade!=null) return fade;
            branch=parent;
        }
        return edge;
    }

    private boolean recorded() {
        return image.hasDisplayList()
                && (virtual || (lensInput.hasDisplayList() && filtered.hasDisplayList()))
                && (strip==null || strip.hasDisplayList())
                && (backdrop==null || backdrop.hasDisplayList())
                && (colors==null || colors.hasDisplayList());
    }

    private boolean moved(Detector.Target t) {
        return sampleX!=t.area.left || sampleY!=t.area.top;
    }

    void reposition(Detector.Target t) {
        parent.getLocationOnScreen(xy);
        int x=t.area.left-xy[0], y=t.area.top-xy[1];
        if (!java.util.Arrays.equals(raised.centers,t.centers)) {
            raised.centers=t.centers;
            edges.fitEnds(t);
            edges.place(motion);
            invalidateSelf();
            if (painted) for (RenderNode icon:raised.icons) icon.discardDisplayList();
            focused=-2;
            raised.invalidateSelf();
        }
        boolean same=!relative.isEmpty() && relative.left==x && relative.top==y && recorded();
        if (same && !moved(t)) return;
        if (!relative.isEmpty()) {
            edges.shift(t.area.left-sampleX,t.area.top-sampleY);
            edges.place(motion);
        }
        sampleX=t.area.left;
        sampleY=t.area.top;
        setZone(t);
        relative.set(x,y,x+w,y+h);
        if (virtual || painted) setBounds(relative);
        if (!same || layer!=null) recordAll(t);
        invalidateSelf();
    }

    private Detector.Target last;
    private void recordAll(Detector.Target t) {
        last=t;
        record(t,image);
        if (!virtual) {
            record(t,lensInput);
            RecordingCanvas c=filtered.beginRecording();
            try { c.drawRenderNode(lensInput); }
            finally { filtered.endRecording(); }
        }
    }
    private void record(Detector.Target t, RenderNode image) {
        RecordingCanvas c=image.beginRecording();
        try {
            c.drawColor(paper);
            if (layer!=null && !video) {
                source.getLocationOnScreen(xy);
                int left=xy[0],top=xy[1],bottom=top+source.getHeight();
                reflected=virtual ? underlayNode==null : bottom<t.area.bottom;
                if (reflected && !virtual) {
                    int fill=Indicators.opaqueFill(original);
                    if (Color.alpha(fill)==255 && (Color.luminance(fill)<.38f)==dark)
                        c.drawColor(fill);
                    // Reflect a full, filtered patch from the visible end of the
                    // page. Leave the feed, its scrolling range and hit boxes alone.
                    int end=Math.min(bottom,t.area.top);
                    int band=Math.min(end-top,Math.min(h,Math.round(52*dp)));
                    edgeSample=band>=28*dp && t.area.top-end<=12*dp && source.getAlpha()==1f
                            && source.getScaleX()==1f && source.getScaleY()==1f && source.getHeight()>=h*2;
                    if (edgeSample) {
                        int save=c.save();
                        c.scale(sx,-image.getHeight()/(float)band);
                        c.translate(left-t.area.left-layer.getLeft()-layer.getTranslationX(),
                                top-end-layer.getTop()-layer.getTranslationY());
                        c.drawRenderNode(layer);
                        c.restoreToCount(save);
                        c.drawColor(dark ? 0x60111316 : 0x50fafafa);
                    }
                    return;
                }
                float x=left-t.area.left-layer.getLeft()-layer.getTranslationX();
                float y=-Math.min(t.area.top-top,source.getHeight())-layer.getTop()-layer.getTranslationY();
                int above=strip==null ? 0 : strip.getHeight()-h;
                if (strip!=null) {
                    RecordingCanvas input=strip.beginRecording();
                    try {
                        input.translate(x,y+above);
                        input.drawRenderNode(layer);
                    } finally { strip.endRecording(); }
                }
                if (underlayNode!=null) {
                    // The same crop replaces opaque corners and feeds the refracted panel.
                    android.view.WindowInsets insets=bar.getRootWindowInsets();
                    int nav=insets==null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
                    int extra=Math.min(nav,Math.max(0,bottom-t.area.bottom));
                    backdrop.setPosition(0,0,w,h+extra);
                    underlay.getLocationOnScreen(xy);
                    RecordingCanvas raw=backdrop.beginRecording();
                    try {
                        int saved=raw.save();
                        raw.translate(xy[0]-t.area.left-underlayNode.getLeft()-underlayNode.getTranslationX(),
                                      xy[1]-t.area.top-underlayNode.getTop()-underlayNode.getTranslationY());
                        raw.drawRenderNode(underlayNode);
                        raw.restoreToCount(saved);
                        if (full) {
                            // A full Compose host may draw the page itself. Its
                            // strip above the tabs covers the sibling wherever
                            // the foreground is opaque. Transparent areas let
                            // the live sibling feed supply the actual colors.
                            raw.scale(1,-1);
                            raw.translate(x,y);
                            raw.drawRenderNode(layer);
                        }
                    } finally { backdrop.endRecording(); }
                }
                if (colors!=null) {
                    // Keep only the filtered background in the shader header.
                    // The second draw starts exactly at the first tab pixel.
                    RecordingCanvas sample=colors.beginRecording();
                    try {
                        sample.scale(colors.getWidth()/(float)w,colors.getHeight()/(float)(strip==null ? h : above));
                        sample.drawRenderNode(strip==null ? backdrop : strip);
                    } finally { colors.endRecording(); }
                    int restore=c.save();
                    c.scale(image.getWidth()/(float)colors.getWidth(),topStrip/(float)colors.getHeight());
                    c.drawRenderNode(colors);
                    c.restoreToCount(restore);
                }
                if (virtual) c.clipRect(0,topStrip,w*sx,topStrip+h*sy);
                c.translate(0,topStrip);
                c.scale(sx,sy);
                if (strip==null) {
                    c.translate(x,y);
                    c.drawRenderNode(layer);
                } else {
                    c.translate(0,-above);
                    c.drawRenderNode(strip);
                }
            }
        } finally { image.endRecording(); }
    }

    void press(float localX, Detector.Target t) {
        int closest=0;
        for (int i=1;i<t.centers.length;i++)
            if (Math.abs(t.centers[i]-localX)<Math.abs(t.centers[closest]-localX)) closest=i;
        axisDecided=false;
        pressedSlot=closest;
        pressCenter=t.centers[closest];
        if (!shown && musicRow) motion.anchor(pressCenter);
        dragging=false;
        shown=true;
        ghost=0;
        motion.press(pressCenter);
        // Quick taps animate without starting the gravity sensor.
        choreographer.postFrameCallbackDelayed(tilt,150);
        requestFrame();
    }

    boolean lockRow(int dx,int dy) {
        if (axisDecided || !indicators.iconRow() || Math.max(Math.abs(dx),Math.abs(dy))<4*dp) return false;
        axisDecided=true;
        return Math.abs(dx)>1.3f*Math.abs(dy);
    }

    // Use window travel, even when an app also translates the page.
    void move(float dx) {
        if (!dragging && Math.abs(dx)<4*dp) return;
        dragging=true;
        float pull=4*dp*(float)Math.tanh(2.7f*dx/w);
        float[] centers=raised.centers;
        motion.drag(Math.max(centers[0],Math.min(centers[centers.length-1],pressCenter+dx)),pull);
        requestFrame();
    }

    void release(boolean cancelled,Detector.Target t) {
        tilt.stop();
        if (!cancelled && dragging && motion.touching && t!=null && commitDrag(t)) {
            requestFrame();
            return;
        }
        // Only remember taps on actual destinations. A drag, a cancellation
        // and Create must never change selection on a metadata-free row.
        if (musicRow && !cancelled && !dragging && motion.touching && t!=null && t.selectable(pressedSlot))
            lastDestination=pressedSlot;
        motion.release(cancelled,SystemClock.uptimeMillis());
        requestFrame();
    }

    // Like the reference bar, letting go after a drag opens the tab under the lens.
    private boolean commitDrag(Detector.Target t) {
        int slot=0;
        for (int i=1;i<t.centers.length;i++)
            if (Math.abs(t.centers[i]-motion.aim())<Math.abs(t.centers[slot]-motion.aim())) slot=i;
        int active=t.active();
        if (musicRow && active<0) active=lastDestination;
        if (active<0 || slot==active || !t.selectable(slot)) return false;
        final int chosen=slot, previous=lastDestination;
        // Run after this touch event finishes dispatching through the app.
        if (!bar.post(() -> {
            if (closed || (bar.hasWindowFocus() && t.click(chosen))) return;
            if (musicRow) lastDestination=previous;
            motion.abandon();
            requestFrame();
        })) return false;
        if (musicRow) lastDestination=slot;
        motion.commit(t.centers[slot],SystemClock.uptimeMillis());
        dragging=false;
        return true;
    }

    int select(Detector.Target t) {
        if (!recorded() || moved(t)) reposition(t);
        if (raised.seat!=null) {
            raised.follow();
            if (!virtual) raised.prepare();
        }
        int active=t.active();
        if (musicRow) {
            if (active>=0) lastDestination=active;
            else active=lastDestination;
        }
        if (virtual) {
            int index=active;
            if (motion.elevation()>.008f) {
                index=0;
                for (int i=1;i<t.centers.length;i++)
                    if (Math.abs(t.centers[i]-motion.x)<Math.abs(t.centers[index]-motion.x)) index=i;
            }
            if (index!=focused || active!=marked) {
                focused=index;
                marked=active;
                image.setRenderEffect(index<0 ? lens.panel :
                        lens.focus(t.centers[index],edges.slot*.5f,edges.bubble,motion.elevation(),
                                active<0 ? -w : t.centers[active],motion.flow()));
                invalidateSelf();
            }
        }
        if (active<0) {
            if (shown && !motion.touching && !scheduled) {
                shown=false;
                raised.hide();
                invalidateSelf();
            }
            return active;
        }
        if (!virtual) indicators.select(t,active);
        if (!shown) {
            shown=true;
            if (!virtual) raised.rest();
            invalidateSelf();
        }
        if (motion.select(t.centers[active])) requestFrame();
        return active;
    }

    private void requestFrame() {
        if (!scheduled && !closed) {
            scheduled=true;
            choreographer.postFrameCallback(this);
        }
    }

    @Override public void doFrame(long frameNanos) {
        scheduled=false;
        if (closed) return;
        try {
            float[] centers=raised.centers;
            float span=centers[centers.length-1]-centers[0];
            if (motion.step(frameNanos/1000000,span,ValueAnimator.getDurationScale())) requestFrame();
            edges.place(motion);
            // Compose also draws the resting tint. A rejected action can
            // send it back to the selected tab after the lift has ended.
            if (virtual) focused=-2;
            settleRaised();
            invalidateSelf();
        } catch (Throwable e) { failed=true; Watcher.warn(e); }
    }

    private void settleRaised() {
        if (motion.elevation()>.008f && shown && raised.readable()) raised.show();
        else if (!virtual && shown) raised.rest();
        else raised.hide();
    }

    private boolean translucent() {
        return video || (!virtual && !painted && (layer==null || (reflected && !edgeSample)));
    }

    private void body(Canvas c,RenderNode image) {
        int inner=c.save();
        if (video || (image==this.image && translucent())) {
            // Keep the real window visible when a reserved row has no feed.
            // The separate raised copy still needs to mask the original icons.
            fallback.setColor(video ? (dark ? 0xc018191d : 0xd6f5f6fa)
                    : dark ? 0xd4212427 : 0xd6f5f6fa);
            c.drawRoundRect(edges.panel,edges.panelCorner,edges.panelCorner,fallback);
        } else if (!failed && c.isHardwareAccelerated()) {
            c.scale(1/sx,1/sy);
            c.translate(0,-topStrip);
            c.drawRenderNode(image);
        } else {
            fallback.setColor(virtual ? 0x14ffffff : dark ? 0x93222222 : 0xa5f7f7f7);
            c.drawRoundRect(edges.panel,edges.panelCorner,edges.panelCorner,fallback);
        }
        c.restoreToCount(inner);
    }

    @Override public void draw(Canvas c) {
        if (closed) return;
        int saved=c.save();
        try {
            c.translate(relative.left,relative.top);
            if (painted && (!c.isHardwareAccelerated() || !raised.ready())) return;
            if (backdrop!=null && !musicRow && c.isHardwareAccelerated()) c.drawRenderNode(backdrop);
            if (virtual && raised.seat!=null) return;
            c.translate(virtual ? Math.round(edges.offset) : edges.offset,0);
            int inside=c.save();
            if (!virtual) {
                float scale=edges.stretch;
                c.scale(scale,scale,w*.5f,edges.panel.centerY());
            }
            edges.shadow(c,!translucent());
            body(c,image);
            // Include the press light in the single warmup frame on native bars.
            edges.finish(c,shown,Math.max(ghost,motion.elevation()),tilt.angle,virtual && c.isHardwareAccelerated());
            c.restoreToCount(inside);
            if (painted) raised.drawTabs(c,1,true);
        } catch (Throwable e) { failed=true; Watcher.warn(e); }
        finally { c.restoreToCount(saved); }
    }

    /** A parent overlay lets the lens extend above and below the host's clip.
     * Its input contains only sibling display lists and the individual buttons.
     * Recording the parent here would introduce a RenderNode cycle. */
    private final class Raised extends Drawable {
        private final RenderNode composite=new RenderNode("GlassNav.Selection");
        // Only the backdrop is downscaled. Render the native artwork
        // and rim at display resolution, including on high-density panels.
        private final float resolution=lens.resolution;
        // Keep a stable render target across the spring's overshoot. The shader
        // still clips to the exact animated size and the icon layer stays cropped.
        private final int maxWidth=(int)Math.ceil(1.83f*edges.slot);

        private final View[] buttons;
        private final RenderNode[] icons;
        private RenderNode[] rawTabs;
        private float[] centers;
        private final RenderNode ink=new RenderNode("GlassNav.Ink");
        private final boolean owned;
        private ViewGroup seat;

        Raised(Detector.Target target) {
            buttons=target.buttons;
            centers=target.centers;
            owned=source instanceof Backdrop;
            icons=new RenderNode[centers.length];
            if (!virtual) for (int i=0;i<icons.length;i++) icons[i]=node(buttons[i]);
        }

        // Use module-owned wrappers only. Never overwrite an app's RenderEffect.
        // The overlay covers the old fill and redraws the same touch controls.
        boolean wrapTabs() {
            if (owned || Math.abs(h-80*dp)>dp || !readable()) return false;
            if (parent.getChildCount()!=buttons.length) return false;
            for (View v:buttons) {
                if (v.getParent()!=bar || v instanceof ViewGroup || v.getWidth()<72*dp
                        || v.getHeight()!=h || !v.getClass().getSimpleName().equals("TabBarButton")) return false;
            }
            rawTabs=icons.clone();
            for (int i=0;i<icons.length;i++) icons[i]=new RenderNode("GlassNav.Tab");
            return true;
        }

        void sizeTabs() {
            for (int i=0;i<icons.length;i++) {
                int width=buttons[i].getWidth();
                if (width<=0 || icons[i].getWidth()==width) continue;
                icons[i].discardDisplayList();
                icons[i].setPosition(0,0,width,h);
                icons[i].setRenderEffect(Lens.separateTab(width,dp));
            }
        }

        boolean ready() {
            for (int i=0;i<icons.length;i++) {
                View b=buttons[i];
                RenderNode raw=rawTabs[i],clean=icons[i];
                if (!raw.hasDisplayList() || b.getWidth()==0 || clean.getWidth()!=b.getWidth()) return false;
                if (clean.hasDisplayList()) continue;
                RecordingCanvas c=clean.beginRecording();
                try {
                    c.translate(-raw.getLeft()-raw.getTranslationX(),-raw.getTop()-raw.getTranslationY());
                    c.drawRenderNode(raw);
                } finally { clean.endRecording(); }
            }
            return true;
        }

        void follow() {
            if (seat==parent) {
                local[0]=relative.left; local[1]=relative.top;
            } else {
                container.getLocationOnScreen(xy);
                parent.getLocationOnScreen(local);
                local[0]+=relative.left-xy[0]; local[1]+=relative.top-xy[1];
            }
            int pad=Math.round(dp*28);
            setBounds(local[0]-pad,local[1]-pad,local[0]+w+pad,local[1]+h+pad);
        }

        void show() { placeOn(container); }

        boolean readable() {
            if (owned || virtual) return true;
            for (RenderNode icon:icons) if (icon==null) return false;
            return true;
        }

        // At rest the app's own artwork shows untouched. A second copy
        // over it doubles edges during the app's transitions and hides its colors.
        void rest() { hide(); }

        private void placeOn(ViewGroup next) {
            if (seat!=next) {
                if (seat!=null) seat.getOverlay().remove(this);
                seat=next;
                follow();
                seat.getOverlay().add(this);
            }
            invalidateSelf();
        }

        void hide() {
            if (seat==null) return;
            seat.getOverlay().remove(this);
            seat=null;
            composite.discardDisplayList();
            ink.discardDisplayList();
        }

        private void drawTabs(Canvas c,float scale,boolean all) {
            if (!(buttons[0].getParent() instanceof ViewGroup row)) return;
            float left=-relative.left-edges.offset-row.getScrollX(),top=-relative.top-row.getScrollY();
            if (row!=parent) {
                left+=row.getX()-parent.getScrollX();
                top+=row.getY()-parent.getScrollY();
            }
            float mid=edges.liftY;
            for (int i=0;i<buttons.length;i++) {
                // Keep artwork registered with the original row at the
                // moving rim. Magnify only when a tab fits inside the lens.
                View b=buttons[i];
                float x=left+b.getX()+b.getWidth()*.5f;
                float distance=all ? 0 : Math.abs(x-edges.bubble.centerX());
                if (distance>(edges.bubble.width()+b.getWidth())*.5f || b.getVisibility()!=View.VISIBLE || b.getAlpha()<=0) continue;
                RenderNode icon=icons[i];
                int saved=c.save();
                float strength=Math.max(0,1-3*distance/edges.slot);
                strength=strength*strength*(3-2*strength);
                // Follow only the lift itself; the artwork may sit off the view's center.
                float zoom=1+(scale-1)*strength;
                float shift=all ? 0 : edges.liftShift*strength;
                if (edges.wide(i) || zoom==1) shift=Math.round(shift);
                if (!edges.wide(i) && zoom!=1) c.scale(zoom,zoom,x,mid+shift);
                c.translate(x-b.getWidth()*.5f,top+b.getY()+shift);
                if (owned) {
                    b.draw(c);
                } else if (icon!=null && icon.hasDisplayList()) {
                    c.translate(-icon.getLeft()-icon.getTranslationX(),-icon.getTop()-icon.getTranslationY());
                    c.drawRenderNode(icon);
                }
                c.restoreToCount(saved);
            }
        }

        // Snapshot animated shader uniforms before drawing either layer.
        void prepare() {
            RectF b=edges.bubble;
            int bw=Math.round(b.width()), bh=Math.round(b.height());
            float corner=edges.bubbleCorner;
            if (corner>=Math.min(b.width(),b.height())*.5f-.001f) corner=Math.min(bw,bh)*.5f;
            int width=Math.max(maxWidth,bw),height=Math.max((int)Math.ceil(3.1f*edges.liftRadius),bh);
            ink.setPosition(0,0,width,height);
            composite.setPosition(0,0,(int)Math.ceil(width*resolution),(int)Math.ceil(height*resolution));
            ink.setRenderEffect(lens.clip(bw,bh,corner,motion.elevation()*Math.min(1,3*Math.abs(motion.flow()))));
            composite.setRenderEffect(lens.raised(bw,bh,Math.max(ghost,motion.elevation()),corner,motion.flow()));
        }

        @Override public void draw(Canvas c) {
            if (closed || seat==null || !c.isHardwareAccelerated() || !bar.isShown() || bar.getAlpha()<.35f) return;
            if (!virtual && !owned) for (RenderNode icon:icons) if (!icon.hasDisplayList()) return;
            int saved=c.save();
            try {
                RectF b=edges.bubble;
                float p=Math.max(ghost,motion.elevation()),zoom=1+.2f*p*edges.lensScale;
                c.translate(local[0]+(virtual ? Math.round(edges.offset) : edges.offset),local[1]);
                if (virtual) {
                    edges.shadow(c,!video);
                    body(c,image);
                    edges.finish(c,shown,p,tilt.angle,true);
                    edges.raised(c,p,tilt.angle);
                    return;
                }
                // Register the ink texture to screen pixels exactly once. The glass
                // underneath and the specular rim can still move by subpixels.
                float inkX=Math.round(b.left+edges.offset)-edges.offset;
                float inkY=Math.round(b.top);
                RecordingCanvas art=ink.beginRecording();
                try {
                    // Warm the clip without replaying the selected tab at rest.
                    if (ghost>0) art.drawColor(0x01ffffff);
                    else {
                        art.translate(-inkX,-inkY);
                        drawTabs(art,zoom,false);
                    }
                } finally { ink.endRecording(); }
                int clipped=c.save();
                c.translate(b.left,b.top);
                RecordingCanvas copy=composite.beginRecording();
                try {
                    copy.scale(resolution,resolution);
                    copy.translate(-b.left,-b.top);
                    // Beyond a reserved panel let the real page show through the lip.
                    // The opaque center still covers the unmagnified tab underneath.
                    boolean clearLip=!video && (reflected || layer==null);
                    copy.drawColor(clearLip ? (dark ? 0x40222222 : 0x40efefef)
                                            : (dark ? 0xff222222 : 0xffefefef));
                    // The rim outside the bar sees raw, unblurred content.
                    if (ghost==0 && layer!=null && !video && !reflected) {
                        source.getLocationOnScreen(xy);
                        int raw=copy.save();
                        copy.translate(xy[0]-sampleX-layer.getLeft()-layer.getTranslationX(),
                                xy[1]-sampleY-layer.getTop()-layer.getTranslationY());
                        copy.drawRenderNode(layer);
                        copy.restoreToCount(raw);
                    }
                    int panel=copy.save();
                    if (!clearLip) copy.translate(0,b.centerY()-edges.panel.centerY());
                    // The panel fades into the exposed backdrop along
                    // the lens rim, including on high-contrast feeds.
                    body(copy,filtered);
                    copy.drawColor(edges.selectionTint(p));
                    if (dark) copy.drawColor(Math.round(8*p)<<24);
                    copy.restoreToCount(panel);
                } finally { composite.endRecording(); }
                composite.setAlpha(ghost>0 ? ghost : 1);
                int low=c.save();
                c.scale(1/resolution,1/resolution);
                c.drawRenderNode(composite);
                c.restoreToCount(low);
                c.translate(inkX-b.left,inkY-b.top);
                c.drawRenderNode(ink);
                c.restoreToCount(clipped);
                edges.raised(c,p,tilt.angle);
            } catch (Throwable e) { failed=true; Watcher.warn(e); }
            finally { c.restoreToCount(saved); }
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private final class Tilt implements SensorEventListener, Choreographer.FrameCallback {
        float angle=-90;
        private SensorManager manager;
        @Override public void doFrame(long frameNanos) {
            if (closed || !motion.touching || !bar.isAttachedToWindow() || !bar.isShown()) return;
            try {
                SensorManager active=bar.getContext().getSystemService(SensorManager.class);
                if (active==null) return;
                Sensor gravity=active.getDefaultSensor(Sensor.TYPE_GRAVITY);
                if (gravity!=null && active.registerListener(this,gravity,SensorManager.SENSOR_DELAY_UI))
                    manager=active;
            } catch (RuntimeException ignored) {} // Tilt is optional on restricted devices.
        }
        void stop() {
            choreographer.removeFrameCallback(this);
            // Freeze the last glint so the rim doesn't snap on release.
            SensorManager active=manager;
            manager=null;
            if (active!=null) active.unregisterListener(this);
        }
        public void onAccuracyChanged(Sensor s,int accuracy) {}
        public void onSensorChanged(SensorEvent event) {
            if (closed || manager==null) return;
            float x=event.values[0],y=-event.values[1];
            float degree=x*x+y*y<1 ? -90 : (float)Math.toDegrees(Math.atan2(y,x));
            // A stationary phone can oscillate across a rounding boundary.
            if (Math.abs(Math.IEEEremainder(degree-angle,360))<4) return;
            angle=degree;
            invalidateSelf();
            if (raised.seat!=null) raised.invalidateSelf();
        }
    }

    @Override public void setAlpha(int alpha) { if (image.setAlpha(alpha/255f)) invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

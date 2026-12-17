package dev.glassnav;

import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;

/** A known native row follows its parent, even when the app slides it offscreen.
 * Discover again only when it changes structure. Virtual rows need periodic checks. */
final class Watcher implements ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnGlobalLayoutListener {
    private final View root;
    private final Window window;
    private final int[] xy = new int[2];
    private Detector.Target target;
    private Glass glass;
    private boolean dirty = true, stopped, paused, tracking, queued, skipped;
    private int width, height, downX, downY;
    private long next, miss, confirmUntil, inspectTree, hiddenSince, probeAfter, measureAfter;
    private long selectionAt;
    private int selected,initialSelection;
    private boolean touching,refitted;
    private boolean wakeFrame;
    private long due;
    private final Runnable retry = this::wake;
    private final Runnable verifyDestination = this::verify;
    private void verify() {
        if (!stopped && target!=null && target.virtual()) {
            inspectTree=next=0;
            root.removeCallbacks(retry);
            wake();
        }
    }
    private void wake() {
        queued = false;
        wakeFrame = true;
        if (!stopped && root.isAttachedToWindow()) root.invalidate();
    }

    Watcher(View root, Window window) {
        this.root = root; this.window = window;
        root.getViewTreeObserver().addOnGlobalLayoutListener(this);
        root.getViewTreeObserver().addOnPreDrawListener(this);
        // A dialog can pause the activity and then uncover a completely idle page.
        root.postInvalidateOnAnimation();
    }

    static void warn(Throwable t) {
        Log.w("GlassNav", "Skipped effect: " + t.getClass().getSimpleName());
    }

    private boolean secure() {
        return (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }

    private void detach() {
        root.removeCallbacks(verifyDestination);
        if (queued) root.removeCallbacks(retry);
        tracking = queued = wakeFrame = false;
        refitted=false;
        next = miss = confirmUntil = hiddenSince = inspectTree = probeAfter = measureAfter = 0;
        Glass old = glass;
        glass = null;
        target = null;
        if (old != null) old.close();
    }

    void pause() {
        if (stopped || paused) return;
        paused = true;
        root.removeCallbacks(verifyDestination);
        root.removeCallbacks(retry);
        queued = wakeFrame = tracking = touching = false;
        if (glass != null) glass.pause();
    }

    boolean resume(View content) {
        if (stopped || root!=content) return false;
        if (!paused) return true;
        paused = false;
        dirty = true;
        next = inspectTree = probeAfter = 0;
        root.postInvalidateOnAnimation();
        return true;
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        try {
            ViewTreeObserver v = root.getViewTreeObserver();
            if (v.isAlive()) {
                v.removeOnPreDrawListener(this);
                v.removeOnGlobalLayoutListener(this);
            }
            detach();
        } catch (Throwable e) { warn(e); }
    }

    void touch(MotionEvent event) {
        if (stopped || paused) return;
        int action = event.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) touching=true;
        else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            touching=false;
            if (measureAfter!=0) schedule(16);
        }
        if (glass==null) return;
        if (!tracking && action != MotionEvent.ACTION_DOWN) return;
        try {
            if (secure()) return;
            int x = (int) event.getRawX(), y = (int) event.getRawY();
            if (action == MotionEvent.ACTION_DOWN) {
                // A parent can drop the end of the previous gesture.
                if (tracking) glass.release(true,null);
                if (!target.virtual()) followHost();
                tracking = target.hit(x, y) && target.host.isShown() && target.host.getAlpha() > .35f
                        && target.buttonsAttached();
                if (tracking) {
                    downX=x; downY=y;
                    glass.press(x-target.area.left, target);
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                // Ask the parent pager to leave horizontal tab drags to the
                // row. Android resets this request when the gesture ends.
                if (glass.lockRow(x-downX,y-downY) && target.host instanceof android.view.ViewGroup group)
                    group.requestDisallowInterceptTouchEvent(true);
                glass.move(x-downX);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_DOWN) {
                tracking = false;
                glass.release(action != MotionEvent.ACTION_UP || !target.hit(x,y), target);
                if (target.virtual() || target.tabRoles) {
                    next = 0;
                    confirmUntil = SystemClock.uptimeMillis()+290;
                    if (target.virtual()) confirmDestination();
                }
            }
        } catch (Throwable e) { warn(e); stop(); }
    }

    private void followHost() {
        target.host.getLocationOnScreen(xy);
        target.area.offsetTo(xy[0]+glass.left(), xy[1]+glass.top());
    }

    @Override public void onGlobalLayout() { dirty = true; }

    // A destination can keep obsolete tab IDs alive after its final recomposition.
    private void confirmDestination() {
        root.removeCallbacks(verifyDestination);
        root.postDelayed(verifyDestination,620);
    }

    private void schedule(long delay) {
        long at = SystemClock.uptimeMillis()+Math.max(16,delay);
        if (queued && due<=at) return;
        if (queued) root.removeCallbacks(retry);
        queued = true;
        due = at;
        root.postDelayed(retry, Math.max(16,delay));
    }

    private void scan(long now) {
        Detector detector = new Detector(root);
        // Compose can keep a detached destination's IDs alive behind a new screen.
        // Confirm ancestry from the root after launch and during long transitions.
        boolean recheck=target!=null && target.virtual() && now>=inspectTree;
        Detector.Target found = target == null || recheck ? null : detector.refresh(target);
        if (found == null) found = detector.find(root);
        if (recheck && found!=null && found.host==target.host && found.virtual()
                && Math.abs(found.area.height()-target.area.height())==1) {
            Detector.Target stable=detector.refresh(target);
            if (stable!=null) found=stable;
        }
        if (found == null && target != null) {
            // Keep a fully hidden row dormant. The next real draw and one
            // trailing check can discover a replacement with new virtual IDs.
            if (hiddenSince!=0) {
                next=now+152;
                return;
            }
            // Compose semantics may briefly have no owner during recomposition.
            if (miss == 0) miss = now;
            if (now-miss < 190) {
                next = now+68;
                schedule(70);
                return;
            }
            detach();
        }
        miss = 0;
        if (found != null && Detector.drawnElsewhere(found)) {
            if (!skipped) Log.i("GlassNav","Skipped bar drawn on a separate surface");
            skipped=true;
            if (target!=null) detach();
            found=null;
        }
        if (found == null) {
            next = now+260;
            return;
        }
        skipped=false;
        if (target != null && (found.host != target.host || found.virtual() != target.virtual()
                || found.area.width() != target.area.width() || found.area.height() != target.area.height()
                || found.centers.length != target.centers.length
                || (found.navigationOnly()!=target.navigationOnly() && glass.sourceChanged(found)))) detach();
        if (target != null && found.current < 0) found.current = target.current;
        target = found;
        if (glass == null) {
            glass = new Glass(found);
            glass.attach(target);
            selected=initialSelection=found.current;
            selectionAt=now;
            if (found.virtual()) {
                inspectTree=now+110;
                schedule(125);
                confirmDestination();
            }
        } else if (found.virtual()) {
            glass.reposition(found);
            if (recheck) inspectTree=now+950;
        }
        next = now + (now < confirmUntil ? 56 : 152);
        if (found.virtual()) next=Math.min(next,inspectTree);
    }

    @Override public boolean onPreDraw() {
        if (stopped || !root.isAttachedToWindow()) return true;
        try {
            if (secure() || !root.isHardwareAccelerated()) {
                if (glass != null) detach();
                return true;
            }
            if (paused) return true;
            long now = SystemClock.uptimeMillis();
            boolean fromTimer = wakeFrame;
            wakeFrame = false;
            if (width != root.getWidth() || height != root.getHeight()) {
                width = root.getWidth(); height = root.getHeight();
                next = 0;
                if (glass != null) detach();
            }
            int bottom=height;
            if (glass!=null) {
                if (target.virtual()) {
                    root.getLocationOnScreen(xy);
                    bottom+=xy[1];
                    // The lens can animate independently of a stationary bar.
                    // Once its host starts moving, follow every display frame.
                    if (dirty || now>=probeAfter || !target.atRest()) {
                        target.followVirtual(xy,bottom);
                        probeAfter=now+32;
                    }
                }
                else followHost();
                if (!glass.valid(target,dirty) || !target.buttonsAttached()) detach();
            }

            if (target != null && !target.virtual()) {
                if (dirty && !target.sameLayout()) {
                    // Do not churn on a lifted bar, translation, or temporarily cleared selection.
                    Detector.Target adjusted = new Detector(root).refresh(target);
                    if (adjusted != null) {
                        if (adjusted.area.width() != target.area.width() || adjusted.area.height() != target.area.height()
                                || !java.util.Arrays.equals(adjusted.buttons,target.buttons)) detach();
                        else {
                            target = adjusted;
                            glass.reposition(target);
                        }
                    }
                }
            }
            // Checking delegated roles constructs node snapshots. Keep those
            // queries off the frame-by-frame path during a drag.
            if (target!=null && target.tabRoles) {
                if (now>=next) {
                    if (!target.refreshRoles()) detach();
                    else next=now+(now<confirmUntil ? 56 : 152);
                }
                if (target!=null && !fromTimer) schedule(next-now+1);
            }
            // A clipped row is still the same row. Keep its full geometry
            // until it comes back, but expire an abandoned offscreen host.
            if (target!=null && target.sliding(bottom)) {
                if (target.area.top<bottom) hiddenSince=0;
                else if (hiddenSince==0) hiddenSince=now;
                else if (now-hiddenSince>1700) detach();
            } else hiddenSince=0;
            if (target == null || (target.virtual() && (!target.sliding(bottom) || hiddenSince!=0))) {
                if (now >= next || (target==null && dirty && next-now<184)) scan(now);
                // Even when this frame scanned, the provider may only publish the
                // new tree after draw. Run one trailing check when the app goes idle.
                if (!fromTimer && (target==null || target.virtual())) schedule(next-now+1);
            }
            if (glass != null) {
                int active=glass.select(target);
                if (!target.virtual() && !refitted) checkArtwork(now,active);
            }
            dirty = false;
        } catch (Throwable e) { warn(e); stop(); }
        return true;
    }

    // Read selection first, including programmatic changes on this very frame.
    private void checkArtwork(long now,int active) {
        if (selected!=active) {
            selected=active;
            selectionAt=now;
        }
        if (dirty) measureAfter=now+160;
        if (measureAfter==0 || touching || tracking) return;
        long due=Math.max(measureAfter,selectionAt+700);
        if (now<due) schedule(due-now+1);
        else if (glass.idle()) {
            measureAfter=0;
            refitted=glass.refit(target,active!=initialSelection);
        }
    }
}

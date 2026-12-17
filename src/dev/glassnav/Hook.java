package dev.glassnav;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import java.util.WeakHashMap;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Hook implements IXposedHookLoadPackage {
    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if (!p.isFirstApplication || p.appInfo == null || p.appInfo.uid % 100000 < 10000
                || p.packageName.equals("dev.glassnav") || p.packageName.equals("com.android.systemui")
                || p.packageName.equals("android")) return;
        Callbacks callbacks = new Callbacks();
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                ((Application) param.thisObject).registerActivityLifecycleCallbacks(callbacks);
                Log.i("GlassNav", "Active in " + p.packageName);
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "dispatchTouchEvent", MotionEvent.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Watcher w = callbacks.live.get((Activity)param.thisObject);
                if (w != null) w.touch((MotionEvent)param.args[0]);
            }
        });
    }

    private static final class Callbacks implements Application.ActivityLifecycleCallbacks {
        private final WeakHashMap<Activity, Watcher> live = new WeakHashMap<>();
        @Override public void onActivityResumed(Activity a) {
            try {
                View root = a.findViewById(android.R.id.content);
                Watcher existing = live.get(a);
                if (existing != null) {
                    if (existing.resume(root)) return;
                    onActivityStopped(a);
                }
                if (root != null) live.put(a, new Watcher(root, a.getWindow()));
            } catch (Throwable ex) {
                onActivityStopped(a);
                Watcher.warn(ex);
            }
        }
        // The outgoing window still draws during a transition or under
        // a translucent activity. Restore its original bar only once hidden.
        @Override public void onActivityPaused(Activity a) {
            Watcher w = live.get(a);
            if (w == null) return;
            try { w.pause(); }
            catch (Throwable ex) {
                onActivityStopped(a);
                Watcher.warn(ex);
            }
        }
        @Override public void onActivityStopped(Activity a) {
            Watcher w = live.remove(a);
            if (w != null) w.stop();
        }
        @Override public void onActivityDestroyed(Activity a) { onActivityStopped(a); }
        @Override public void onActivityCreated(Activity a, Bundle state) {}
        @Override public void onActivityStarted(Activity a) {}
        @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
    }
}

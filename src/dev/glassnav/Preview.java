package dev.glassnav;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

public final class Preview extends Activity {
    private static final String[] NAMES = {"Dawn","Tide","Dusk","Night"};
    // The same glass tones as the app icon and lens, used for every accent in this chrome.
    private static final int ACCENT = 0xff5ce7d4, ACCENT2 = 0xff6b93f5;
    private static final String[] STEPS = {
        "Open your active LSPosed or Vector manager.",
        "Enable GlassNav under Modules, then choose one ordinary app to start. Leave System Framework and System UI unchecked.",
        "Force-stop that app in Android settings, then reopen it.",
    };
    private Watcher watcher;
    private FrameLayout root;
    private LinearLayout bar;
    private Landscape view;
    private int choice;
    private boolean enabled = true;

    static abstract class Icon extends View {
        Icon(Preview preview) { super(preview); }
    }

    private int dp(float f) { return Math.round(f * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        if (state != null) {
            choice = state.getInt("choice");
            enabled = state.getBoolean("enabled");
        }
        root = new FrameLayout(this);
        view = new Landscape(this, choice);
        root.addView(view);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.VERTICAL);
        TextView name = label("GlassNav", 25);
        name.setLetterSpacing(-.035f);
        title.addView(name);
        TextView sub = label("LIVE PREVIEW", 10);
        sub.setLetterSpacing(.18f);
        sub.setTextColor(0xc6ffffff);
        title.addView(sub);
        header.addView(title, new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout help = new LinearLayout(this);
        help.setGravity(Gravity.CENTER_VERTICAL);
        help.setBackground(chip());
        help.setPadding(dp(18),0,dp(18),0);
        help.setFocusable(true);
        help.setOnClickListener(v -> showSetup());
        View helpDot = new View(this);
        helpDot.setBackground(dot());
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(8),dp(8));
        dotParams.rightMargin = dp(8);
        help.addView(helpDot, dotParams);
        TextView helpLabel = label("Set up", 14);
        helpLabel.setGravity(Gravity.CENTER_VERTICAL);
        help.addView(helpLabel, new LinearLayout.LayoutParams(-2,-2));
        header.addView(help,new LinearLayout.LayoutParams(-2,dp(48)));
        root.addView(header, new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));

        Switch toggle = new Switch(this);
        toggle.setText("Glass  ");
        toggle.setTextSize(15);
        toggle.setTextColor(Color.WHITE);
        toggle.setContentDescription("Glass in preview");
        toggle.setPadding(dp(17),0,dp(14),0);
        toggle.setBackground(chip());
        toggle.setThumbTintList(ColorStateList.valueOf(0xffffffff));
        toggle.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},
                new int[]{ACCENT,0x85afbdd5}));
        toggle.setChecked(enabled);
        toggle.setOnCheckedChangeListener((v,on) -> { enabled=on; refresh(); });
        root.addView(toggle, new FrameLayout.LayoutParams(-2,dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        bar = new LinearLayout(this);
        bar.setBackgroundColor(0xff101b30);
        for (int i=0; i<NAMES.length; i++) {
            int which = i;
            LinearLayout cell = new LinearLayout(this);
            cell.setGravity(Gravity.CENTER);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setFocusable(true);
            cell.setContentDescription(NAMES[i]);
            cell.setOnClickListener(v -> pick(which));
            View icon = new Icon(this) {
                final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c) {
                    pen.setStyle(Paint.Style.STROKE); pen.setStrokeWidth(1.8f);
                    pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeJoin(Paint.Join.ROUND);
                    pen.setColor(Color.WHITE);
                    c.scale(getWidth()/28f,getHeight()/28f);
                    if (which==0) {
                        c.drawCircle(14,14,5.5f,pen);
                        for (int j=0;j<8;j++) { c.drawLine(14,3,14,5,pen); c.rotate(45,14,14); }
                    } else if (which==1) {
                        for (int j=0;j<3;j++) {
                            Path path=new Path(); path.moveTo(3,9+j*6);
                            path.cubicTo(9,0+j*6,17,16+j*6,25,7+j*6); c.drawPath(path,pen);
                        }
                    } else if (which==2) {
                        c.drawArc(7,9,21,23,180,180,false,pen);
                        c.drawLine(2,16,26,16,pen); c.drawLine(5,20,23,20,pen); c.drawLine(10,24,18,24,pen);
                        c.drawLine(14,3,14,5,pen); c.drawLine(4,7,6,9,pen); c.drawLine(24,7,22,9,pen);
                    } else {
                        Path path=new Path(); path.moveTo(12,3); path.cubicTo(-2,7,3,29,19,23);
                        path.quadTo(23,21,24,17); path.cubicTo(14,20,8,11,12,3); c.drawPath(path,pen);
                        c.drawLine(20,4,20,10,pen);c.drawLine(17,7,23,7,pen);
                    }
                }
            };
            cell.addView(icon,new LinearLayout.LayoutParams(dp(24),dp(24)));
            TextView text=label(NAMES[i],12);
            text.setGravity(Gravity.CENTER);
            text.setPadding(0,dp(2),0,0);
            text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(text);
            bar.addView(cell, new LinearLayout.LayoutParams(0,-1,1));
        }
        root.addView(bar,new FrameLayout.LayoutParams(-1,dp(76),Gravity.BOTTOM));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            header.setPadding(i.left+dp(22),i.top+dp(16),i.right+dp(22),0);
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams)bar.getLayoutParams();
            params.setMargins(i.left+dp(8),0,i.right+dp(8),i.bottom+dp(6));
            bar.setLayoutParams(params);
            FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams)toggle.getLayoutParams();
            tp.bottomMargin = i.bottom+dp(102);
            toggle.setLayoutParams(tp);
            return insets;
        });
        setContentView(root);
        pick(choice);
    }

    private GradientDrawable chip() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x8b0d1a32);
        d.setCornerRadius(dp(30)); d.setStroke(dp(1),0x53ffffff);
        return d;
    }
    private TextView label(String s,int size) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }
    private TextView body(String s) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(14.5f); t.setTextColor(0xdeffffff);
        t.setLineSpacing(dp(3), 1f);
        return t;
    }
    private GradientDrawable dot() {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setOrientation(GradientDrawable.Orientation.TL_BR);
        d.setColors(new int[]{ACCENT,ACCENT2});
        return d;
    }
    private Drawable ripple() {
        TypedValue v = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, v, true);
        return getResources().getDrawable(v.resourceId, getTheme());
    }

    // A row with a small accent-gradient number badge, like the app icon's own lens.
    private LinearLayout stepRow(int n,String text) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.TOP);
        TextView badge = new TextView(this);
        badge.setText(String.valueOf(n));
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(12.5f);
        badge.setTextColor(0xff0b1a2e);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badge.setBackground(dot());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(23),dp(23));
        bp.topMargin = dp(1); bp.rightMargin = dp(13);
        row.addView(badge, bp);
        row.addView(body(text), new LinearLayout.LayoutParams(0,-2,1));
        return row;
    }

    // A rounded card over a dimmed scene, instead of the stock system alert dialog.
    private void showSetup() {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(0xf2101e30);
        cardBg.setCornerRadius(dp(24));
        cardBg.setStroke(dp(1), 0x2bffffff);
        card.setBackground(cardBg);
        card.setPadding(dp(22),dp(22),dp(22),dp(14));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        View titleDot = new View(this);
        titleDot.setBackground(dot());
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(11),dp(11));
        dotParams.rightMargin = dp(11);
        titleRow.addView(titleDot, dotParams);
        TextView title = label("Use GlassNav in other apps", 18);
        titleRow.addView(title);
        LinearLayout.LayoutParams titleRowParams = new LinearLayout.LayoutParams(-1,-2);
        titleRowParams.bottomMargin = dp(14);
        card.addView(titleRow, titleRowParams);

        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1,-2);
        gap.bottomMargin = dp(16);
        card.addView(body("This preview works on its own — the switch above only changes this screen."), gap);

        for (int i=0;i<STEPS.length;i++) {
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1,-2);
            rp.bottomMargin = dp(i==STEPS.length-1 ? 18 : 14);
            card.addView(stepRow(i+1,STEPS[i]), rp);
        }

        TextView footer = body("Temporary root needs an active hooking framework in this session. To undo, remove the app from scope and restart it.");
        footer.setTextColor(0x93ffffff);
        footer.setTextSize(12.5f);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1,-2);
        footerParams.bottomMargin = dp(14);
        card.addView(footer, footerParams);

        TextView done = new TextView(this);
        done.setText("Done");
        done.setAllCaps(false);
        done.setTextColor(ACCENT);
        done.setTextSize(15);
        done.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        done.setGravity(Gravity.CENTER);
        done.setPadding(dp(14),dp(9),dp(14),dp(9));
        done.setBackground(ripple());
        done.setFocusable(true);
        done.setOnClickListener(v -> dialog.dismiss());
        FrameLayout footerRow = new FrameLayout(this);
        footerRow.addView(done, new FrameLayout.LayoutParams(-2,-2, Gravity.END));
        card.addView(footerRow);

        FrameLayout outer = new FrameLayout(this);
        outer.setPadding(dp(26),0,dp(26),0);
        outer.addView(card, new FrameLayout.LayoutParams(-1,-2, Gravity.CENTER));
        dialog.setContentView(outer);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(.6f);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.show();
    }

    private void pick(int n) {
        choice=n;
        for (int i=0; i<bar.getChildCount(); i++) {
            bar.getChildAt(i).setSelected(i==n);
            bar.getChildAt(i).setAlpha(i==n ? 1 : .85f);
        }
        view.change(n);
    }
    private void refresh() {
        if (watcher!=null) watcher.stop();
        watcher=enabled ? new Watcher(root,getWindow()) : null;
        root.invalidate();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (watcher!=null) watcher.touch(e);
        return super.dispatchTouchEvent(e);
    }
    @Override protected void onResume() { super.onResume(); refresh(); }
    @Override protected void onPause() {
        if (watcher!=null) watcher.stop();
        watcher=null;
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("choice",choice); state.putBoolean("enabled",enabled);
        super.onSaveInstanceState(state);
    }
}

package dev.glassnav;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class Preview extends Activity {
    private static final String[] NAMES = {"Dawn","Tide","Dusk","Night"};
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
        TextView help = label("Set up", 14);
        help.setGravity(Gravity.CENTER);
        help.setBackground(chip());
        help.setFocusable(true);
        help.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Use GlassNav in other apps")
                .setMessage("This preview works on its own. The switch only changes this screen.\n\n1. Open your active LSPosed or Vector manager.\n\n2. Enable GlassNav under Modules. Choose one ordinary app to start. Leave System Framework and System UI unchecked.\n\n3. Force-stop that app, then reopen it.\n\nTemporary root needs an active hooking framework in this session. To undo, remove the app from scope and restart it.")
                .setPositiveButton("Done",null).show());
        header.addView(help,new LinearLayout.LayoutParams(dp(86),dp(48)));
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
                new int[]{0xff43ffd2,0x85afbdd5}));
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

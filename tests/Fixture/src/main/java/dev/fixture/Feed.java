package dev.fixture;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;

/** Same 12-second scroll in both runs. Only the layout run mutates the tab strip. */
public final class Feed extends Activity implements Choreographer.FrameCallback {
    private static final int[] ICONS = {android.R.drawable.ic_menu_view,
            android.R.drawable.ic_media_play, android.R.drawable.ic_menu_send,
            android.R.drawable.ic_menu_search, android.R.drawable.ic_menu_myplaces};
    private static final String[] LABELS = {"Home", "Clips", "Inbox", "Search", "Profile"};
    private static final int[] COLORS = {0xffef8752, 0xff69afbc, 0xff856bb8, 0xffe598a9};
    private FrameLayout root;
    private LinearLayout row;
    private ListView list;
    private boolean stress;
    private int lastY, phase = -1;
    private long start;

    private int dp(float d) { return Math.round(d * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        stress = "layout".equals(getIntent().getStringExtra("kind"));
        root = new FrameLayout(this);
        list = new ListView(this);
        list.setVerticalScrollBarEnabled(false);
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return 100; }
            @Override public Object getItem(int index) { return index; }
            @Override public long getItemId(int index) { return index; }
            @Override public View getView(int index, View recycled, ViewGroup parent) {
                Card card = recycled == null ? new Card() : (Card) recycled;
                card.index = index;
                card.caption = "Field notes   /   " + (index + 1);
                card.invalidate();
                return card;
            }
        });
        root.addView(list);
        installRow(0);
        setContentView(root);
        root.post(() -> Choreographer.getInstance().postFrameCallback(this));
    }

    private final class Card extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int index;
        String caption;
        Card() {
            super(Feed.this);
            setLayoutParams(new ListView.LayoutParams(-1, dp(242)));
        }
        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xff0e1219);
            paint.setColor(Color.WHITE);
            paint.setTextSize(dp(15));
            canvas.drawText(caption, dp(16), dp(31), paint);
            paint.setColor(COLORS[index % COLORS.length]);
            canvas.drawRoundRect(dp(12), dp(48), getWidth()-dp(12), dp(221), dp(14), dp(14), paint);
            paint.setColor(0x97fff6d5);
            canvas.drawCircle(getWidth() * (index % 2 == 0 ? .74f : .26f), dp(116), dp(48), paint);
            paint.setColor(0x9a102b4e);
            for (int i = 0; i < 7; i++) {
                float x = getWidth() * (.06f + i * .13f);
                canvas.drawRoundRect(x, dp(75 + (index + i) % 4 * 28),
                        x + getWidth() * .10f, dp(210), dp(9), dp(9), paint);
            }
        }
    }

    private void installRow(int active) {
        if (row != null) root.removeView(row);
        row = new LinearLayout(this);
        row.setBackground(pill(0xff161b25));
        for (int i = 0; i < ICONS.length; i++) {
            final int tab = i;
            ImageView button = new ImageView(this);
            button.setContentDescription(LABELS[i]);
            button.setImageResource(ICONS[i]);
            button.setColorFilter(Color.WHITE);
            button.setPadding(dp(10), dp(10), dp(10), dp(10));
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_selected}, pill(0xff292d37));
            states.addState(new int[]{}, pill(Color.TRANSPARENT));
            button.setBackground(states);
            button.setOnClickListener(v -> select(tab));
            row.addView(button, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, dp(48), Gravity.BOTTOM);
        params.setMargins(dp(20), 0, dp(20), dp(28));
        root.addView(row, params);
        select(active);
    }

    private GradientDrawable pill(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(24));
        d.setColor(color);
        return d;
    }

    private void select(int tab) {
        for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).setSelected(tab == i);
    }

    @Override public void doFrame(long frame) {
        if (!root.isAttachedToWindow()) return;
        if (start == 0) {
            start = frame;
            Log.i("GlassFeed", stress ? "Layout start" : "Scroll start");
        }
        int ms = (int) Math.min(12000, (frame - start) / 1_000_000);
        int y = dp(ms * .72f);
        list.scrollListBy(y - lastY);
        lastY = y;
        if (stress) layoutCycle(ms % 6000);
        if (ms < 12000) Choreographer.getInstance().postFrameCallback(this);
        else Log.i("GlassFeed", "Done");
    }

    private void layoutCycle(int ms) {
        // Moving the host across the bottom edge should not restart the effect every frame.
        float travel = Math.max(0, Math.min(1, Math.min(ms - 750, 1750 - ms) / 350f));
        row.setTranslationY(dp(82) * travel);
        row.requestLayout();
        int next = ms < 750 ? 0 : ms < 1750 ? 1 : ms < 2250 ? 2 : ms < 2430 ? 3
                : ms < 3200 ? 4 : ms < 4350 ? 5 : 6;
        if (next == phase) return;
        phase = next;
        switch (phase) {
            case 0: select(0); break;
            case 3: select(-1); break;
            case 4: select(2); break;
            case 5: installRow(4); break;
            case 6: select(1); break;
        }
        Log.i("GlassFeed", "Phase " + phase + " @ " + ms + " ms");
    }

    @Override protected void onDestroy() {
        Choreographer.getInstance().removeFrameCallback(this);
        super.onDestroy();
    }
}

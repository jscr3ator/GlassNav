package dev.fixture;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Independent four-tab dark list and compact five-tab nested selector. */
public class Journal extends Activity {
    private int dp(float f) { return Math.round(getResources().getDisplayMetrics().density*f); }
    private LinearLayout tabs;
    private TextView title;
    private boolean compact, proxies, player, faded;
    private final int[] slots={R.id.feed_tab,R.id.clips_tab,R.id.direct_tab,R.id.search_tab,R.id.profile_tab};
    private final String[] labels={"Today","Archive","Places","Saved","Profile"};
    private final int[] icons={android.R.drawable.ic_menu_today,android.R.drawable.ic_menu_agenda,
            android.R.drawable.ic_menu_mylocation,android.R.drawable.btn_star_big_on,android.R.drawable.ic_menu_myplaces};
    private GradientDrawable shape(int color,float radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    private TextView text(String name,int size,int color) {
        TextView t=new TextView(this);
        t.setText(name); t.setTextColor(color); t.setTextSize(size);
        return t;
    }
    // A canvas button draws a 64 x 32 dp fill and icon together. The red
    // badge overlaps the fill. Both the badge and icon must survive filtering.
    private final class TabBarButton extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int index;
        TabBarButton(int index) {
            super(Journal.this);
            this.index=index;
            setContentDescription(labels[index]);
            setOnClickListener(v -> select(index));
            setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x3f667aaa),null,null));
        }
        @Override protected void onDraw(Canvas c) {
            float x=getWidth()*.5f;
            if (isSelected()) {
                paint.setColor(0xffdae0f8);
                c.drawRoundRect(x-dp(32),dp(8),x+dp(32),dp(40),dp(16),dp(16),paint);
            }
            paint.setColor(isSelected() ? 0xff1e4d94 : 0xff454850);
            if (index==0) c.drawCircle(x,dp(24),dp(10),paint);
            else c.drawRoundRect(x-dp(10),dp(14),x+dp(10),dp(34),dp(3),dp(3),paint);
            paint.setTextSize(dp(14));
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText(labels[index],x,dp(58),paint);
            if (index==0) {
                paint.setColor(0xffd21c24);
                c.drawCircle(x+dp(13),dp(16),dp(4),paint);
            }
        }
    }

    private SurfaceView movie() {
        SurfaceView movie=new SurfaceView(this);
        movie.getHolder().addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder holder) {}
            public void surfaceDestroyed(SurfaceHolder holder) {}
            public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {
                Canvas c=holder.lockCanvas();
                if (c==null) return;
                try {
                    c.drawColor(0xff945330);
                    Paint paint=new Paint();
                    paint.setColor(0xff239195);
                    for (int x=0;x<width;x+=dp(64)) c.drawRect(x,0,x+dp(32),height,paint);
                } finally { holder.unlockCanvasAndPost(c); }
            }
        });
        return movie;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        compact="compact".equals(getIntent().getStringExtra("kind"));
        String kind=getIntent().getStringExtra("kind");
        boolean shade="shade".equals(kind);
        boolean video="video".equals(kind) || "videoLate".equals(kind);
        // A long feed with a video far above the bar, or a video card that scrolls under it.
        boolean videoTop="videoTop".equals(kind), videoFeed="videoFeed".equals(kind);
        boolean pager="pager".equals(kind) || video;
        proxies=pager || "frames".equals(kind);
        FrameLayout root=new FrameLayout(this) {
            private float startX;
            @Override public boolean onInterceptTouchEvent(MotionEvent e) {
                if (!pager) return false;
                if (e.getActionMasked()==MotionEvent.ACTION_DOWN) startX=e.getX();
                if (e.getActionMasked()!=MotionEvent.ACTION_MOVE || Math.abs(e.getX()-startX)<dp(9)) return false;
                android.util.Log.i("GlassPager","Page intercepted");
                return true;
            }
        };
        root.setBackgroundColor(Color.BLACK);
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout feed=new LinearLayout(this);
        feed.setOrientation(LinearLayout.VERTICAL);
        feed.setPadding(dp(12),dp(72),dp(12),dp(110));
        title=text("Today",32,Color.WHITE);
        title.setPadding(dp(14),0,0,dp(18));
        feed.addView(title);
        String[] names={"Morning light","Coastal trail","Shelter cove","North head","Evening train","Windy hill","Sunset point","Lake view"};
        for(int i=0;i<(videoTop || videoFeed ? 140 : 22);i++) {
            if (videoFeed && i==12) {
                LinearLayout.LayoutParams clip=new LinearLayout.LayoutParams(-1,dp(220));
                clip.bottomMargin=dp(12);
                feed.addView(movie(),clip);
            }
            LinearLayout card=new LinearLayout(this);
            if (shade) {
                GradientDrawable cover=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        i%2==0 ? new int[]{0xff007765,0xffc7507e} : new int[]{0xffaa411e,0xff0751ad});
                cover.setCornerRadius(dp(8));
                card.setBackground(cover);
            } else card.setBackground(shape(i%8==0 ? 0xff17392b : 0xff232323,16));
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(22),0,dp(12),0);
            TextView name=text(names[i%8],18,0xffeeeeee);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(name);
            TextView summary=text("Field journal     /     Entry "+(i+1)+"     /     December",14,0xffaaaaaa);
            summary.setPadding(0,dp(6),0,0);
            card.addView(summary);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(104));
            lp.bottomMargin=dp(12);
            feed.addView(card,lp);
        }
        scroll.addView(feed);
        root.addView(scroll);
        if (videoTop) root.addView(movie(),new FrameLayout.LayoutParams(-1,dp(240),Gravity.TOP));
        if (video) {
            FrameLayout page=new FrameLayout(this);
            root.addView(page,-1,-1);
            FrameLayout media=new FrameLayout(this);
            page.addView(media,-1,-1);
            Runnable show=() -> {
                SurfaceView movie=new SurfaceView(this);
                movie.getHolder().addCallback(new SurfaceHolder.Callback() {
                    public void surfaceCreated(SurfaceHolder holder) {}
                    public void surfaceDestroyed(SurfaceHolder holder) {}
                    public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {
                        Canvas c=holder.lockCanvas();
                        if (c==null) return;
                        try {
                            c.drawColor(0xff945330);
                            Paint paint=new Paint();
                            paint.setColor(0xff239195);
                            for (int x=0;x<width;x+=dp(64)) c.drawRect(x,0,x+dp(32),height,paint);
                            paint.setColor(Color.WHITE);
                            paint.setTextSize(dp(20));
                            c.drawText("SurfaceView",dp(32),dp(100),paint);
                        } finally { holder.unlockCanvasAndPost(c); }
                    }
                });
                media.addView(movie,-1,-1);
            };
            if ("videoLate".equals(kind)) {
                page.postDelayed(show,1600);
                page.postDelayed(media::removeAllViews,5200);
            } else show.run();
        }
        tabs=new LinearLayout(this);
        tabs.setBackground(shape(0xff181818,32));
        faded="mutedPlayer".equals(kind);
        player="player".equals(kind) || faded || shade;
        if (player) {
            // The closest sibling is only a scrim. Artwork lives in the ScrollView beneath it.
            if (shade) {
                View scrim=new View(this);
                scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x00000000,0xd0000000,0xfa000000}));
                root.addView(scrim,new FrameLayout.LayoutParams(-1,dp(156),Gravity.BOTTOM));
            }
            // The tab state is expressed by label color on a nested control.
            // The fourth button performs an action without changing pages.
            TextView track=text("    Evening lights                     ✓      ▶",16,Color.WHITE);
            track.setBackground(shape(shade ? 0xff440c25 : 0xff292929,6));
            track.setGravity(Gravity.CENTER_VERTICAL);
            track.setOnClickListener(v -> title.setText("Player"));
            FrameLayout.LayoutParams playerFrame=new FrameLayout.LayoutParams(-1,dp(56),Gravity.BOTTOM);
            playerFrame.setMargins(dp(8),0,dp(8),dp(shade ? 71 : 72));
            root.addView(track,playerFrame);
            tabs.setId(R.id.tab_bar);
            tabs.setBackgroundColor(shade ? Color.TRANSPARENT : 0xcc111111);
            String[] names4={"Home","Search","Your Library","Create"};
            for (int i=0;i<4;i++) {
                labels[i]=names4[i];
                int index=i;
                FrameLayout cell=new FrameLayout(this);
                FrameLayout shell=new FrameLayout(this);
                LinearLayout button=new LinearLayout(this);
                button.setGravity(Gravity.CENTER);
                button.setOrientation(LinearLayout.VERTICAL);
                button.setOnClickListener(v -> {
                    if (index==3) title.setText("Create");
                    else select(index);
                });
                ImageView glyph=new ImageView(this);
                glyph.setImageResource(icons[i]);
                button.addView(faded ? text(new String[]{"◆","○","▤","+"}[i],20,Color.WHITE) : glyph,dp(24),dp(24));
                TextView caption=text(labels[i],11,Color.WHITE);
                caption.setGravity(Gravity.CENTER);
                button.addView(caption);
                shell.addView(button,-1,-1);
                cell.addView(shell,-1,-1);
                tabs.addView(cell,new LinearLayout.LayoutParams(0,-1,1));
            }
            FrameLayout.LayoutParams bottom=new FrameLayout.LayoutParams(-1,dp(shade ? 47 : 58),Gravity.BOTTOM);
            bottom.bottomMargin=dp(shade ? 15 : 14);
            root.addView(tabs,bottom);
            select(0);
            setContentView(root);
            return;
        }
        if ("painted".equals(kind)) {
            tabs.setId(R.id.tab_bar);
            tabs.setBackgroundColor(Color.WHITE);
            for (int i=0;i<2;i++) tabs.addView(new TabBarButton(i),new LinearLayout.LayoutParams(0,-1,1));
            FrameLayout.LayoutParams frame=new FrameLayout.LayoutParams(-1,dp(80),Gravity.BOTTOM);
            frame.bottomMargin=dp(24);
            root.addView(tabs,frame);
            select(0);
            setContentView(root);
            return;
        }
        int count=compact || proxies ? 5 : 4;
        if (proxies) {
            tabs.setId(R.id.tab_bar);
            tabs.setPadding(dp(24),dp(12.5f),dp(24),dp(18.8f));
        }
        for(int i=0;i<count;i++) {
            int index=i;
            if (proxies) {
                FrameLayout slot=new FrameLayout(this);
                slot.setId(slots[i]);
                slot.setOnClickListener(v -> select(index));
                slot.setContentDescription(labels[i]);
                ImageView glyph=new ImageView(this);
                if(i<4) glyph.setId(R.id.tab_icon);
                glyph.setImageResource(icons[i]);
                if (pager && i==4) {
                    glyph.setImageDrawable(shape(Color.rgb(219,219,219),32));
                } else glyph.setColorFilter(i==4 ? Color.rgb(255,173,36) : Color.WHITE);
                int size=dp(i==4 ? 30 : 24);
                slot.addView(glyph,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
                tabs.addView(slot,new LinearLayout.LayoutParams(0,-1,1));
                continue;
            }
            LinearLayout slot=new LinearLayout(this);
            LinearLayout label=new LinearLayout(this);
            label.setOrientation(LinearLayout.VERTICAL);
            label.setGravity(Gravity.CENTER);
            ImageView icon=new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setColorFilter(Color.WHITE);
            label.addView(icon,dp(26),dp(26));
            if (!compact) {
                TextView name=text(labels[i],11,Color.WHITE);
                name.setGravity(Gravity.CENTER);
                label.addView(name);
            }
            label.setContentDescription(labels[i]);
            label.setOnClickListener(v -> select(compact ? index : tabs.indexOfChild(v)));
            slot.addView(label,new LinearLayout.LayoutParams(-1,-1));
            if (compact) tabs.addView(slot,new LinearLayout.LayoutParams(0,-1,1));
            else {
                slot.removeView(label);
                tabs.addView(label,new LinearLayout.LayoutParams(0,-1,1));
            }
        }
        int mx=proxies?0:dp(compact?24:28);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,dp(proxies?79.3f:compact?48:64),Gravity.BOTTOM);
        lp.setMargins(mx,0,mx,proxies?0:dp(32));
        root.addView(tabs,lp);
        select(0);
        setContentView(root);
        // Only the middle cells exchange places. The outside bounds stay identical.
        if ("swap".equals(getIntent().getStringExtra("kind"))) tabs.postDelayed(() -> {
            View archive=tabs.getChildAt(1);
            tabs.removeView(archive);
            tabs.addView(archive,2);
            String name=labels[1]; labels[1]=labels[2]; labels[2]=name;
            select(2);
        },1500);
        if (getIntent().getBooleanExtra("scroll",false)) scroll.postDelayed(() -> scroll.smoothScrollTo(0,dp(388)),600);
    }
    private void select(int index) {
        for(int i=0;i<tabs.getChildCount();i++) {
            View v=tabs.getChildAt(i);
            if (player) {
                ViewGroup shell=(ViewGroup)((ViewGroup)v).getChildAt(0);
                ViewGroup button=(ViewGroup)shell.getChildAt(0);
                int color=index==i ? Color.WHITE : 0xffbcbcbc;
                if (faded) {
                    button.setAlpha(i==index ? 1f : .67f);
                    continue;
                }
                ((ImageView)button.getChildAt(0)).setColorFilter(color);
                ((TextView)button.getChildAt(1)).setTextColor(color);
                continue;
            }
            if (compact) v=((ViewGroup)v).getChildAt(0);
            v.setSelected(index==i);
            if (proxies) v.setBackground(index==i ? new android.graphics.drawable.InsetDrawable(shape(0xff25282c,28),0) : null);
            if (compact) v.setBackground(index==i ? shape(0xff25282c,28) : null);
        }
        title.setText(labels[index]);
    }
}

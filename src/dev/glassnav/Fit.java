package dev.glassnav;

import static java.lang.Math.*;

/**
 * Bar-local pixels. The resting pill fits artwork where possible while keeping
 * a constant gap inside the panel and staying clear of adjacent artwork.
 * The pill box is relative to the selected tab's center x.
 */
final class Fit {
    static final class Box {
        final float left,top,right,bottom,corner;

        Box(float l,float t,float r,float b) { this(l,t,r,b,0); }
        Box(float l,float t,float r,float b,float c) {
            left=l; top=t; right=r; bottom=b; corner=c;
        }

        float halfWidth() { return (right-left)*.5f; }
        float halfHeight() { return (bottom-top)*.5f; }
        float cy() { return (top+bottom)*.5f; }
        float radius() { return min(halfWidth(),halfHeight()); }
        boolean capsule() { return corner>=radius()-.001f; }

        static Box union(Box a,Box b) {
            if (a==null) return b;
            if (b==null) return a;
            return new Box(min(a.left,b.left),min(a.top,b.top),max(a.right,b.right),max(a.bottom,b.bottom));
        }

        Box padded(float pad) { return padded(pad,pad); }
        Box padded(float x,float y) {
            return new Box(left-x,top-y,right+x,bottom+y);
        }
    }

    // Normalize before combining: any tab can acquire the active icon position and label.
    static final class Artwork {
        Box icons,labels;
        // Absolute horizontal reach of the drawn row, for the capsule's ends.
        float iconLeft=Float.MAX_VALUE,iconRight=-Float.MAX_VALUE;
        float labelLeft=Float.MAX_VALUE,labelRight=-Float.MAX_VALUE;
        private float iconWidth,iconHeight;
        private int count;
        // Per tab, in add order: half widths about the tab center.
        final java.util.ArrayList<float[]> tabs=new java.util.ArrayList<>();

        void add(float center,Box icon,Box label) {
            tabs.add(new float[]{center,
                    icon==null ? -1 : max(center-icon.left,icon.right-center),
                    label==null ? -1 : max(center-label.left,label.right-center)});
            if (icon!=null) {
                count++;
                iconWidth=max(iconWidth,icon.right-icon.left);
                iconHeight=max(iconHeight,icon.bottom-icon.top);
                icons=Box.union(icons,relative(icon,center));
                iconLeft=min(iconLeft,icon.left);
                iconRight=max(iconRight,icon.right);
            }
            if (label!=null) {
                labels=Box.union(labels,relative(label,center));
                // A label shown only on the selected tab can appear on any tab.
                float reach=max(center-label.left,label.right-center);
                labelLeft=min(labelLeft,center-reach);
                labelRight=max(labelRight,center+reach);
            }
        }

        private static Box relative(Box b,float x) {
            return new Box(b.left-x,b.top,b.right-x,b.bottom);
        }

        Box all() { return Box.union(icons,labels); }

        boolean grew(Artwork old,boolean switched) {
            // A single reused label can change its text size on selection. Icons
            // can move vertically too. Across selections require new or larger icons.
            if (labels!=null && (old.labels==null || labels.bottom>old.labels.bottom+1 ||
                    labels.top<old.labels.top-1)) return true;
            if (switched) return count>old.count || iconWidth>old.iconWidth+1 || iconHeight>old.iconHeight+1;
            return larger(icons,old.icons) || larger(labels,old.labels);
        }

        private static boolean larger(Box a,Box b) {
            return a!=null && (b==null || a.halfWidth()>b.halfWidth() || a.halfHeight()>b.halfHeight());
        }
    }

    enum Panel { CAPSULE, ROUNDED, OVERFLOW }
    enum Pill { CAPSULE, ROUNDED }

    final Box panel,pill;
    final Panel panelOption;
    final Pill pillOption;
    final float verticalGap,gap;
    private final float dp,travel,width,first,last;
    private final float[] centers,widths;

    static boolean fullWidth(float width,float root) { return width>=root*.946f; }

    // Horizontal inset of a rounded end at a point `depth` in from its straight edge.
    static float inset(float corner,float depth) {
        if (depth>=corner) return 0;
        depth=max(0,depth);
        return corner-(float)sqrt(depth*(2*corner-depth));
    }

    Fit(float w,float h,float dp,boolean fullWidth,float[] centers,Artwork art,
            float left,float right,float bottom,Box base,Box rest) {
        this.dp=dp;
        width=w;
        int n=centers.length;
        first=centers[0];
        last=centers[n-1];
        float halfSlot=w/(2*n);
        for (int i=1;i<n;i++) halfSlot=min(halfSlot,(centers[i]-centers[i-1])*.5f);
        float floor=fullWidth ? 4*dp : 2*dp;
        float lo=max(left,floor), hi=min(right,w-floor);
        bottom=min(bottom,h);

        Box icons=art.icons==null ? null : art.icons.padded(1.5f*dp);
        Box labels=art.labels==null ? null : art.labels.padded(dp,.5f*dp);
        Box content=Box.union(icons,labels);

        // Vertical: grow the capsule to hold the content inside the pill before moving it.
        float cy=base.cy(), r=base.halfHeight();
        float g=max(2*dp,content==null ? r*.13f : min(4*dp,r*.125f));
        if (content!=null) {
            float need=max(cy-content.top,content.bottom-cy)+g;
            float room=min(cy,bottom-cy);
            if (need>r) r=min(need,max(r,room));
            if (need>r) {
                // Still short: center on the content as far as the bar allows.
                float target=content.cy();
                r=min(need,bottom*.5f);
                cy=max(r,min(bottom-r,target));
            }
            // Badges can extend beyond the icon. Keep the full strip available
            // on compact rows, even when the text pulls the center downward.
            if (icons!=null && labels!=null && bottom<=58*dp) {
                float top=min(dp,cy-r), end=max(bottom-dp,cy+r);
                cy=(top+end)*.5f;
                r=(end-top)*.5f;
            }
            // Leave a 6.5% inset except when wide artwork needs the space.
            g=max(2*dp,halfSlot-content.halfWidth()>=r*.5f ? r*.13f : min(4*dp,r*.125f));
            // Preserve a visible gap, but spend spare padding on unusually low labels.
            float clearance=min(content.top-(cy-r),cy+r-content.bottom);
            if (labels!=null) clearance=min(clearance,min(art.labelLeft-lo,hi-art.labelRight)-dp);
            g=min(g,max(1.25f*dp,clearance*.6f));
            // Leave more radius for the outer arc when a long end caption
            // sits close to both the side and bottom of a compact strip.
            if (labels!=null && bottom<=58*dp && min(art.labelLeft-lo,hi-art.labelRight)<r*.6f)
                g=min(g,1.65f*dp);
        }
        gap=g;
        float rp=r-g;

        // Icons and labels meet the rounded ends at different heights: check each.
        Box[] parts={icons,labels};
        float[] reachL={icons==null ? 0 : art.iconLeft-1.5f*dp, labels==null ? 0 : art.labelLeft-dp};
        float[] reachR={icons==null ? 0 : art.iconRight+1.5f*dp, labels==null ? 0 : art.labelRight+dp};
        // Sparse virtual rows can have long captions with no measurable bounds.
        float pref=min(n<4 && content==null ? halfSlot : 1.355f*rp,62*dp);
        float marginLimit=min(base.left,w-base.right);
        if (n>=4) marginLimit=min(marginLimit,max(6*dp,min(first,w-last)-g-pref));
        // Each tab's own artwork, padded like the shared boxes. Unmeasured rows have none.
        int k0=art.tabs.size()==n ? n : 0;
        float[] iconHalf=new float[n], labelHalf=new float[n], reach=new float[n];
        for (int i=0;i<n;i++) {
            float[] t=k0==n ? art.tabs.get(i) : null;
            iconHalf[i]=t==null || t[1]<0 ? -1 : t[1]+1.5f*dp;
            labelHalf[i]=t==null || t[2]<0 ? -1 : t[2]+dp;
            reach[i]=max(iconHalf[i],labelHalf[i]);
        }
        // A pill may grow until 1 dp short of a neighbor's artwork.
        float[] limit=new float[n];
        for (int i=0;i<n;i++) {
            float l=Float.MAX_VALUE;
            if (i>0) l=min(l,centers[i]-centers[i-1]-max(0,reach[i-1])-dp);
            if (i<n-1) l=min(l,centers[i+1]-centers[i]-max(0,reach[i+1])-dp);
            limit[i]=min(l,max(halfSlot,62*dp));
        }

        // If a line is taller than the row, still solve horizontal clearance.
        // A tall line must never widen the pill into a neighboring tab.
        float cmin=min(rp,10*dp), corner=cmin, margin=lo;
        float[] widths=new float[n];
        float[] cut=new float[2];
        boolean fits=false;
        for (float c=rp;;c=max(cmin,c-.5f*dp)) {
            float room=Float.MAX_VALUE;
            for (int k=0;k<2;k++) {
                Box b=parts[k];
                if (b==null) continue;
                cut[k]=inset(c,min(b.top-(cy-rp),cy+rp-b.bottom));
                // The end pill hugs the capsule's end, so the row must clear gap + arc.
                room=min(room,min(reachL[k]-lo,hi-reachR[k])-g-cut[k]);
            }
            float m=max(lo,min(marginLimit,lo+room));
            float end=min(first-m-g,w-m-g-last);
            // On dense rows follow the end arc, moving in by at most 2 dp
            // for the preferred shape. Wider artwork is checked below.
            float even=n>=4 ? max(min(end,halfSlot),min(end+2*dp,pref)) : min(end,pref);
            boolean ok=room>=-.001f;
            for (int i=0;i<n;i++) {
                float need=min(c,rp), lim=limit[i];
                if (iconHalf[i]>=0) need=max(need,iconHalf[i]+cut[0]);
                if (labelHalf[i]>=0) need=max(need,labelHalf[i]+cut[1]);
                // An end pill wider than its end room shifts inward by the excess,
                // so it reaches its neighbor twice as fast.
                if (n>1 && (i==0 || i==n-1)) {
                    float e=i==0 ? first-m-g : w-m-g-last;
                    if (lim>e) lim=(lim+e)*.5f;
                    lim=min(lim,e+3*dp);
                }
                ok&=need<=lim+.001f;
                widths[i]=max(dp,min(lim,max(need,even)));
            }
            corner=c;
            margin=m;
            if (ok || c<=cmin) {
                fits=ok && (content==null || (content.top>=cy-rp-.001f && content.bottom<=cy+rp+.001f));
                break;
            }
        }
        overflow=!fits;
        this.centers=centers.clone();
        this.widths=widths;
        float p=0;
        for (float v:widths) p=max(p,v);
        float narrow=Float.MAX_VALUE;
        for (float v:widths) narrow=min(narrow,v);
        corner=min(corner,min(rp,narrow));
        pill=new Box(-p,cy-rp,p,cy+rp,corner);
        pillOption=pill.capsule() ? Pill.CAPSULE : Pill.ROUNDED;
        Box shell=new Box(margin,cy-r,w-margin,cy+r,corner+g);
        panel=shell;
        panelOption=overflow ? Panel.OVERFLOW : shell.capsule() ? Panel.CAPSULE : Panel.ROUNDED;
        verticalGap=min(panel.top,h-panel.bottom);
        travel=fullWidth ? max(0,min(panel.left-floor,w-floor-panel.right)) : Float.MAX_VALUE;
    }

    private boolean overflow;

    // The resting pill: centered on its tab, or pushed in to follow an end of the capsule.
    float restX(float x) {
        int n=centers.length;
        float l=panel.left+gap+widths[0], r=panel.right-gap-widths[n-1];
        return max(l,min(r,x));
    }

    // Each tab has its own width; between tabs the spring blends them.
    float restHalf(float x) {
        int n=centers.length;
        float c=max(centers[0],min(centers[n-1],x));
        for (int i=1;i<n;i++) if (c<=centers[i]) {
            float t=(c-centers[i-1])/max(1e-3f,centers[i]-centers[i-1]);
            return widths[i-1]+(widths[i]-widths[i-1])*t;
        }
        return widths[n-1];
    }

    float offset(float pull) { return max(-travel,min(travel,pull)); }

    float stretch(float w,float offset,float pressure) {
        float arm=max(w*.5f-panel.left,panel.right-w*.5f);
        float room=min(panel.left-abs(offset),verticalGap);
        float growth=min(8*dp,max(0,room-dp))*pressure/panel.halfWidth();
        return 1+min(growth,(travel-abs(offset))/arm);
    }

    // Whether newly measured artwork still fits the current shapes.
    boolean covers(Artwork art) {
        int n=centers.length;
        if (art.tabs.size()!=n) return false;
        Box[] parts={art.icons==null ? null : art.icons.padded(1.5f*dp),
                art.labels==null ? null : art.labels.padded(dp,.5f*dp)};
        float[] reachL={art.iconLeft-1.5f*dp,art.labelLeft-dp}, reachR={art.iconRight+1.5f*dp,art.labelRight+dp};
        float[] cut=new float[2];
        for (int k=0;k<2;k++) {
            Box b=parts[k];
            if (b==null) continue;
            if (b.top<pill.top-.001f || b.bottom>pill.bottom+.001f) return false;
            cut[k]=inset(pill.corner,min(b.top-pill.top,pill.bottom-b.bottom));
            if (!overflow && (reachL[k]-gap-cut[k]<panel.left-.001f || reachR[k]+gap+cut[k]>panel.right+.001f)) return false;
        }
        for (int i=0;i<n;i++) {
            float[] t=art.tabs.get(i);
            if (t[1]>=0 && t[1]+1.5f*dp+cut[0]>widths[i]+.001f) return false;
            if (t[2]>=0 && t[2]+dp+cut[1]>widths[i]+.001f) return false;
        }
        return true;
    }
}

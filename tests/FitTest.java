package dev.glassnav;

import dev.glassnav.Fit.Box;
import java.util.Random;
import static java.lang.Math.*;

/** Concentric layout: pill always present, a constant gap inside the capsule, artwork inside the pill. */
public final class FitTest {
    private static final float EPS=.01f;
    private static final Random random=new Random(0x617274);
    private static int bars,overflow,rounded,samples,realistic;

    // Same rounded-rect distance the shaders use.
    private static double sdf(Box b,float x,float y) {
        double dx=abs(x-((double)b.left+b.right)*.5)-((double)b.right-b.left)*.5+b.corner;
        double dy=abs(y-((double)b.top+b.bottom)*.5)-((double)b.bottom-b.top)*.5+b.corner;
        return hypot(max(0,dx),max(0,dy))+min(max(dx,dy),0)-b.corner;
    }

    private static Box at(Box b,float x) { return new Box(b.left+x,b.top,b.right+x,b.bottom,b.corner); }

    // Every sampled point of `inner` (its rounded outline) lies at least `clear` inside `outer`.
    private static boolean shapeInside(Box outer,Box inner,float clear) {
        int k=64;
        for (int i=0;i<k;i++) {
            double a=2*PI*i/k;
            float r=inner.corner;
            float cx=(float)(cos(a)>=0 ? inner.right-r : inner.left+r), cy=(float)(sin(a)>=0 ? inner.bottom-r : inner.top+r);
            float x=(float)(cx+r*cos(a)), y=(float)(cy+r*sin(a));
            samples++;
            if (sdf(outer,x,y)>-clear+EPS) return false;
        }
        return true;
    }

    private static boolean boxInside(Box shape,Box art,float pad) {
        if (art==null) return true;
        float l=art.left-pad,r=art.right+pad,t=art.top-pad*.5f,b=art.bottom+pad*.5f;
        for (int j=0;j<=10;j++) {
            float u=l+(r-l)*j/10,v=t+(b-t)*j/10;
            samples+=4;
            if (sdf(shape,u,t)>EPS || sdf(shape,u,b)>EPS || sdf(shape,l,v)>EPS || sdf(shape,r,v)>EPS) return false;
        }
        return true;
    }

    static Fit fit(float dp,float w,float h,float[] c,Box[] icons,Box[] labels,boolean full) {
        Fit.Artwork art=new Fit.Artwork();
        for (int i=0;i<c.length;i++) art.add(c[i],icons[i],labels[i]);
        float r=min(h*.5f-dp,h>72*dp ? 36*dp : 32*dp), cy=h*.5f;
        Box all=art.all();
        if (all!=null && all.cy()>2*dp && all.cy()<h-2*dp) cy=all.cy();
        r=max(16*dp,min(r,min(cy,h-cy)-dp));
        cy=max(r+dp,min(h-r-dp,cy));
        float space=min(c[0],w-c[c.length-1]), halfW=all==null ? 0 : max(-all.left,all.right);
        float m=full ? max(6*dp,min(12*dp,space-max(37*dp,halfW+12*dp))) : 4*dp;
        Box base=new Box(m,cy-r,w-m,cy+r,r);
        return new Fit(w,h,dp,full,c,art,2*dp,w-2*dp,h,base,base);
    }

    static void check(String name,float dp,float w,float h,float[] c,Box[] icons,Box[] labels,boolean full,boolean mustCapsule) {
        Fit f=fit(dp,w,h,c,icons,labels,full);
        bars++;
        if (f.panelOption==Fit.Panel.OVERFLOW) overflow++;
        if (f.panelOption==Fit.Panel.ROUNDED) rounded++;
        if (f.pill==null) throw new AssertionError(name+": no pill");
        if (full && f.panel.left<4*dp-EPS) throw new AssertionError(name+": margin "+f.panel.left/dp);
        float halfSlot=w/(2*c.length);
        for (int i=1;i<c.length;i++) halfSlot=min(halfSlot,(c[i]-c[i-1])*.5f);
        if (abs(f.panel.corner-f.pill.corner-f.gap)>EPS) throw new AssertionError(name+": not concentric");
        for (int i=0;i<c.length;i++) {
            float half=f.restHalf(c[i]);
            Box p=at(new Box(-half,f.pill.top,half,f.pill.bottom,f.pill.corner),f.restX(c[i]));
            if (!shapeInside(f.panel,p,f.gap-.01f*dp)) throw new AssertionError(name+": pill "+i+" leaves the capsule gap");
            if (abs(f.restX(c[i])-c[i])>3*dp+EPS)
                throw new AssertionError(name+": pill shifted too far from its icon");
            if (f.panelOption!=Fit.Panel.OVERFLOW &&
                    (!boxInside(p,icons[i],1.4f*dp) || !boxInside(p,labels[i],.9f*dp)))
                throw new AssertionError(name+": tab "+i+" artwork outside its pill");
            // Even a row too short to contain the ink must respect its neighbors.
            for (int j=i-1;j<=i+1;j+=2) {
                if (j<0 || j>=c.length) continue;
                for (Box a:new Box[]{icons[j],labels[j]})
                    if (a!=null && p.left<a.right-EPS && p.right>a.left+EPS && p.top<a.bottom && p.bottom>a.top)
                        throw new AssertionError(name+": pill on tab "+i+" covers tab "+j);
            }
        }
        if (mustCapsule && (f.panelOption!=Fit.Panel.CAPSULE || f.pillOption!=Fit.Pill.CAPSULE))
            throw new AssertionError(name+": expected capsules, got "+f.panelOption+"/"+f.pillOption);
    }

    // A tab: icon of size `s` dp centered at x, top at `iy`; optional label of width `lw` below it.
    static Box icon(float dp,float x,float iy,float s) { return new Box(x-s*dp*.5f,iy*dp,x+s*dp*.5f,(iy+s)*dp); }
    static Box label(float dp,float x,float ly,float lw,float lh) {
        return lw<=0 ? null : new Box(x-lw*dp*.5f,ly*dp,x+lw*dp*.5f,(ly+lh)*dp);
    }

    static void bar(String name,float dp,float wdp,float hdp,float iy,float is,float ly,float[] lws,boolean mustCapsule) {
        int n=lws.length;
        float w=wdp*dp, h=hdp*dp;
        float[] c=new float[n];
        Box[] icons=new Box[n], labels=new Box[n];
        for (int i=0;i<n;i++) {
            c[i]=w*(2*i+1)/(2*n);
            icons[i]=icon(dp,c[i],iy,is);
            labels[i]=label(dp,c[i],ly,lws[i],16);
        }
        Fit f=fit(dp,w,h,c,icons,labels,true);
        check(name,dp,w,h,c,icons,labels,true,mustCapsule);
        if (!name.startsWith("random")) System.out.printf("  %s: panel %s, pill %s, margin %.1f dp%n",name,f.panelOption,f.pillOption,f.panel.left/dp);
    }

    private static void musicTabs() {
        // The reference's four centers relative to its 620 x 139 panel.
        float dp=2.25f, margin=12*dp, w=620+2*margin, h=139+2*dp;
        float[] c={margin+91,margin+237,margin+383,margin+529};
        Box[] icons=new Box[4],labels=new Box[4];
        for (int i=0;i<4;i++) {
            float x=c[i];
            icons[i]=new Box(x-23,30+dp,x+23,76+dp);
            labels[i]=new Box(x-36,94+dp,x+36,109+dp);
        }
        check("Four music tabs",dp,w,h,c,icons,labels,true,true);
        Fit f=fit(dp,w,h,c,icons,labels,true);
        assert abs(f.panel.left-margin)<.5f && abs(f.gap-9)<.5f;
        assert abs(f.pill.halfHeight()*2-121)<.5f;
        for (float x:c) assert abs(f.restHalf(x)*2-164)<.5f && abs(f.restX(x)-x)<.5f;

        // When captions can't be measured, reserve extra room on sparse rows.
        for (int n=2;n<=4;n++) {
            float[] centers=new float[n];
            for (int i=0;i<n;i++) centers[i]=384*(i+.5f)/n;
            Fit row=fit(1,384,72,centers,new Box[n],new Box[n],true);
            if (n<4) {
                assert row.panel.left==12;
                assert abs(row.restHalf(centers[0])-min(62,centers[0]-12-row.gap))<EPS;
            } else assert abs(row.restHalf(centers[0])/row.pill.halfHeight()-1.355f)<.01f;
        }
        // The two virtual Record You captions sit low in an 80 dp row.
        float[] centers={264,815};
        Fit recorder=fit(2.8125f,1080,225,centers,new Box[2],new Box[2],true);
        assert boxInside(at(recorder.pill,264),new Box(155,143,372,169),2.8125f);
        assert boxInside(at(recorder.pill,815),new Box(703,143,929,169),2.8125f);
    }

    private static void dashboard() {
        float[] c={108,324,540,756,972};
        int[] labelHalf={68,57,38,83,36};
        Box[] icons=new Box[5],labels=new Box[5];
        for (int i=0;i<5;i++) {
            icons[i]=new Box(c[i]-34,25,c[i]+34,93);
            labels[i]=new Box(c[i]-labelHalf[i],110,c[i]+labelHalf[i],135);
        }
        check("Short dashboard",2.8125f,1080,141,c,icons,labels,true,false);
        Fit fit=fit(2.8125f,1080,141,c,icons,labels,true);
        assert fit.panelOption!=Fit.Panel.OVERFLOW;
        assert fit.panel.top<=3 && fit.panel.bottom>=138;
        for (int i=0;i<5;i++) labels[i]=new Box(labels[i].left,100,labels[i].right,125);
        check("Compact dashboard after label lift",2.8125f,1080,141,c,icons,labels,true,false);
        fit=fit(2.8125f,1080,141,c,icons,labels,true);
        assert fit.panelOption!=Fit.Panel.OVERFLOW && fit.gap<=1.65f*2.8125f+EPS;
        for (int i=0;i<5;i++) labels[i]=new Box(labels[i].left,103,labels[i].right,141);
        check("Tall line boxes",2.8125f,1080,141,c,icons,labels,true,false);
    }

    private static void lateCaption() {
        Fit.Artwork initial=new Fit.Artwork(), settled=new Fit.Artwork();
        initial.add(180,new Box(146,17,214,85),new Box(132,104,228,132));
        settled.add(180,new Box(146,28,214,96),new Box(132,126,228,154));
        assert settled.grew(initial,false) && settled.grew(initial,true);
        assert !settled.grew(settled,false);
        float[] centers={180,540,900};
        Box[] icons=new Box[3],labels=new Box[3];
        for(int i=0;i<3;i++) {
            float x=centers[i];
            icons[i]=new Box(x-34,28,x+34,124);
            labels[i]=new Box(x-119,126,x+119,160);
        }
        Fit f=fit(2.8125f,1080,180,centers,icons,labels,true);
        assert f.panelOption!=Fit.Panel.OVERFLOW && f.pill.bottom>154;
        assert f.restHalf(540)>114;
    }

    public static void main(String[] args) {
        musicTabs();
        dashboard();
        lateCaption();
        // Bars shaped like the ones on the test device (411 dp phone unless noted).
        bar("YouTube",2.625f,411,56,8,24,34,new float[]{30,34,72,40},true);
        bar("Maps",2.625f,411,64,12,24,38,new float[]{44,28,58},true);
        bar("Spotify-style",2.625f,411,56,8,20,32,new float[]{32,40,64,40},true);
        bar("Material shifting",2.625f,411,80,14,24,44,new float[]{34,46,38,40},true);
        bar("Google Clock",2.625f,411,80,14,24,46,new float[]{46,76,46,66,56},false);
        bar("Canvas LMS",2.625f,411,80,14,24,46,new float[]{50,44,30,70,30},false);
        bar("Instagram icons",2.625f,411,48,12,24,0,new float[]{0,0,0,0,0},true);
        // The deliberately oversized fixture: must keep a pill, may overflow.
        bar("Fixture extreme",2.8125f,384,80,14,24,46,new float[]{62.6f,44,30,76,30},false);

        for (int t=0;t<20000;t++) {
            float dp=1.5f+random.nextFloat()*2.5f;
            int n=2+random.nextInt(5);
            float wdp=280+random.nextFloat()*220, hdp=48+random.nextFloat()*48;
            float is=18+random.nextFloat()*14;
            boolean labeled=random.nextFloat()<.7f;
            float iy=max(2,(hdp-is-(labeled ? 20 : 0))*.5f+(random.nextFloat()-.5f)*10);
            float ly=iy+is+2+random.nextFloat()*4;
            if (labeled && ly+16>hdp-1) { labeled=false; }
            float[] lws=new float[n];
            float slot=wdp/n;
            boolean wide=t%2==0;
            for (int i=0;i<n;i++) lws[i]=labeled ? random.nextFloat()*slot*(wide ? 1.05f : .85f) : 0;
            int before=overflow;
            bar("random "+t,dp,wdp,hdp,iy,is,ly,lws,false);
            if (!wide && overflow>before) realistic++;
        }
        System.out.printf("FitTest realistic labels (<=85%% of a tab): %d of 10000 overflow%n",realistic);
        System.out.printf("FitTest %d bars, %d rounded, %d overflow, %d samples%n",bars,rounded,overflow,samples);
    }
}

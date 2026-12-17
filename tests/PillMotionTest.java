package dev.glassnav;

public final class PillMotionTest {
    private static void rest(PillMotion p, long time, float center) {
        for (int i = 0; i < 60 && p.step(time + 16L * i, 300, 1); i++) {
            assert p.pressure >= 0 && p.pressure <= 1;
            assert p.scaleX >= .81f && p.scaleX <= 1.82f;
            assert p.scaleY >= .79f && p.scaleY <= 1.74f;
        }
        assert p.x == center && p.pressure == 0 && p.scaleX == 1 && p.scaleY == 1 && p.flow()==0;
        assert !p.step(time + 1000, 300, 1);
    }

    public static void main(String[] args) {
        PillMotion p = new PillMotion(50);
        assert !p.select(50);
        assert p.select(250);
        assert p.step(0, 300, 1);
        assert p.x > 50 && p.x < 250 && p.scaleX > 1 && p.scaleY < 1;

        // The same elapsed time at 60 Hz, 120 Hz, and with one long frame.
        PillMotion fast = new PillMotion(50), slow = new PillMotion(50);
        fast.select(250);
        slow.select(250);
        for (int i = 0; i <= 12; i++) fast.step(Math.round(i * 1000f / 120), 300, 1);
        for (int i = 1; i <= 6; i++) p.step(Math.round(i * 1000f / 60), 300, 1);
        slow.step(0, 300, 1);
        slow.step(200, 300, 2);
        assert Math.abs(fast.x - p.x) < .001 && Math.abs(slow.x - p.x) < .001;
        assert Math.abs(fast.scaleX - p.scaleX) < .001;
        rest(p, 116, 250);

        p.press(150);
        p.release(false, 1200);
        p.step(1200, 300, 1);
        p.step(1270, 300, 1);
        float before = p.x;
        p.press(450);
        p.release(false, 1271);
        assert !p.select(150); // The previous tap arrived late.
        assert p.x == before;
        for (int time=1280;time<=1360;time+=16) p.step(time,300,1);
        assert p.x > 365;
        assert p.select(450);
        rest(p, 1376, 450);

        p.press(450);
        p.step(2400, 300, 1);
        p.drag(260,-4);
        p.step(2432, 300, 1);
        assert p.touching && p.pressure > .34f && p.x > 260 && p.x < 325;
        assert p.offset()==-4;
        p.release(false, 2432);
        p.step(2448,300,1);
        assert p.offset()>-4 && p.offset()<-3;

        rest(p, 2464, 450);
        assert p.offset()==0;

        p.press(50);
        p.step(3500, 300, 1);
        p.release(true, 3501);
        p.step(3580, 300, 1);
        assert p.x > 435;
        rest(p, 3600, 450);

        p.press(250);
        p.release(false, 4700);
        p.step(4700, 300, 1);
        for (int time=4720;time<=4840;time+=20) p.step(time,300,1);
        assert p.x < 265;
        rest(p, 4880, 450); // Rejected tap expires even without a selection callback.
        assert p.select(50);
        assert !p.step(6000, 300, 0) && p.x == 50 && p.pressure == 0;
        p.press(50);
        for(int i=0; i<100; i++) p.step(7000+i*8,300,1);
        assert p.scaleX==78f/56f && p.scaleY==78f/56f && p.pressure==1;
        p.release(false,7900);
        rest(p,7900,50);
        p.press(350); p.release(false,9100); p.select(350);
        for(int time=9100; time<=9250; time+=15) p.step(time,300,1);
        assert p.pressure>.9f && p.scaleY>1.25f;
        rest(p,9266,350);
        PillMotion left=new PillMotion(350),right=new PillMotion(50);
        left.press(50); right.press(350);
        for (int t=0;t<32;t+=8) {
            left.step(t,300,1); right.step(t,300,1);
        }
        assert left.scaleX>1 && left.scaleX==right.scaleX;
        assert left.scaleY<1 && left.scaleY==right.scaleY;
        assert left.flow()<0 && left.flow()==-right.flow();
        assert Math.abs(left.x+right.x-400)<.001;
        left.drag(300,-3);
        left.release(true,32);
        assert !left.step(40,300,0) && left.offset()==0 && left.x==350 && left.flow()==0;
        right.drag(250,4);
        right.release(false,32);
        right.press(150);
        for (int t=40;t<1040;t+=8) right.step(t,300,1);
        assert right.offset()==0 && right.x==150;
        // A destination confirmed while the finger is down must not block
        // a second app-driven navigation just after release.
        PillMotion held=new PillMotion(50);
        held.press(250);
        assert !held.select(250);
        for (int i=0; i<60; i++) held.step(i*16,300,1);
        held.release(false,960);
        assert held.select(350);
        held.step(976,300,1);
        assert held.x>250;
        rest(held,992,350);
        // A quick drag stretches sideways, compresses on arrival, then rebounds.
        held.press(350);
        for (int t=2000;t<3000;t+=16) held.step(t,300,1);
        held.drag(50,-4);
        for (int t=3000;t<=3032;t+=16) held.step(t,300,1);
        assert held.scaleX>PillMotion.HELD+.2f && held.flow()<0;
        for (int t=3048;t<=3144;t+=16) held.step(t,300,1);
        assert held.scaleX<PillMotion.HELD-.02f;
        for (int t=3160;t<=4000;t+=16) held.step(t,300,1);
        assert held.scaleX==PillMotion.HELD && held.flow()==0;
        // Reverse a held drag at 120 Hz. The lens should move immediately
        // without flipping from maximum stretch to squeeze in one frame.
        PillMotion reverse=new PillMotion(50);
        reverse.press(50);
        for (int t=0;t<800;t+=8) reverse.step(t,300,1);
        reverse.drag(350,4);
        for (int t=800;t<=864;t+=8) reverse.step(t,300,1);
        float previousWidth=reverse.scaleX, previousX=reverse.x;
        reverse.drag(50,-4);
        reverse.step(872,300,1);
        assert reverse.x<previousX && previousWidth-reverse.scaleX<.28f;
        reverse.release(false,880);
        rest(reverse,880,50);
        // Down and up can arrive in the same frame. Both short and long
        // jumps must lift and refract before reaching the new destination.
        for (int hz : new int[]{60,90,120,144}) {
            for (int delta : new int[]{100,400,-100,-400}) {
                float from=delta>0 ? 50 : 450, to=from+delta;
                PillMotion jump=new PillMotion(from);
                jump.press(to);
                jump.release(false,0);
                assert jump.select(to);
                boolean raised=false;
                float peak=0;
                for (int i=0; i<hz; i++) {
                    long t=Math.round(1000f*i/hz);
                    jump.step(t,400,1);
                    float travel=(jump.x-from)/delta;
                    peak=Math.max(peak,jump.elevation());
                    if (travel>.2f && travel<.75f && jump.elevation()>.65f
                            && jump.scaleX>jump.scaleY+.2f && jump.flow()*delta>0) raised=true;
                }
                assert raised && peak>.76f;
                assert jump.x==to && jump.elevation()==0;
            }
        }
        PillMotion tap = new PillMotion(50);
        tap.press(250);
        tap.step(0,300,1);
        tap.step(24,300,1);
        tap.step(48,300,1);
        assert tap.elevation()>.4f && tap.x>50;
        tap.release(false,48);
        tap.select(250);
        tap.step(72,300,1);
        tap.step(100,300,1);
        tap.step(128,300,1);
        assert tap.pressure>.85f && tap.elevation()>.85f;
        rest(tap,144,250);
        tap.press(50);
        tap.step(1200,300,1);
        tap.step(1224,300,1);
        tap.step(1248,300,1);
        tap.step(1272,300,1);
        assert tap.elevation()>.6f;
        for (int time=1280;time<=1600;time+=16) tap.step(time,300,1);
        assert tap.elevation()>.99f;
        tap.release(false,1600);
        rest(tap,1616,250);
        assert tap.elevation()==0;
        tap.press(250);
        tap.step(2650,300,1);
        tap.drag(270,1);
        tap.step(2666,300,1);
        assert tap.elevation()>0;
        tap.release(true,2666);
        assert !tap.step(2682,300,0) && tap.elevation()==0;
        PillMotion stalled=new PillMotion(50);
        stalled.press(350);
        stalled.release(false,0);
        stalled.select(350);
        stalled.step(0,300,1);
        stalled.step(120,300,1);
        assert stalled.x>90 && stalled.x<180 && stalled.elevation()>.3f;
        rest(stalled,136,350);
        // A rapid tap back must reverse immediately, even if a stale
        // notification for the first destination arrives after the retap.
        for (boolean confirmed : new boolean[]{true,false}) {
            PillMotion back=new PillMotion(50);
            back.press(450);
            back.release(false,0);
            if (confirmed) assert back.select(450);
            for (int t=0;t<=64;t+=16) back.step(t,400,1);
            float turn=back.x;
            back.press(50);
            back.release(false,65);
            if (!confirmed) assert !back.select(450);
            back.step(72,400,1);
            assert back.x<turn;
            float returning=back.x;
            back.step(88,400,1);
            assert back.x<returning;
            assert back.select(50);
            rest(back,104,50);
        }
        PillMotion late=new PillMotion(50);
        late.press(450);
        late.release(false,0);
        for (int t=0;t<=144;t+=16) late.step(t,400,1);
        float prior=late.x;
        late.step(208,400,1);
        assert late.x>prior && late.select(450);
        prior=late.x;
        late.step(224,400,1);
        assert late.x>prior;
        rest(late,240,450);
        PillMotion unknown=new PillMotion(200);
        unknown.anchor(150);
        unknown.press(150);
        unknown.release(false,0);
        for (int i=0;i<60;i++) {
            unknown.step(i*16,300,1);
            assert unknown.x==150;
        }
        unknown.press(250);
        unknown.release(false,1000);
        unknown.select(250);
        rest(unknown,1000,250);
        unknown.press(350);
        unknown.release(false,2200);
        rest(unknown,2200,250); // Create keeps the prior destination.
        System.out.println("Pill motion checks passed");

        // A drag released over another tab travels there and waits for the app.
        PillMotion d = new PillMotion(50);
        d.press(50);
        for (int i=0;i<10;i++) d.step(20000+i*16,300,1);
        d.drag(250,3);
        for (int i=10;i<20;i++) d.step(20000+i*16,300,1);
        assert d.aim()==250;
        d.commit(250,20320);
        assert !d.touching;
        for (int t=20336;t<=20640;t+=16) d.step(t,300,1);
        assert d.x>200 : d.x;
        assert d.select(250);
        rest(d,20656,250);
        // A refused click returns to the actual selection.
        d.press(250);
        d.step(21000,300,1);
        d.drag(50,-3);
        for (int i=1;i<10;i++) d.step(21000+i*16,300,1);
        d.commit(50,21160);
        d.step(21176,300,1);
        d.abandon();
        rest(d,21192,250);
}
}

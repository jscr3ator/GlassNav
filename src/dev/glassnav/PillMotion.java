package dev.glassnav;

/** Same spring constants and held size as FloatingBottomBar. Units are pixels and uptime ms. */
final class PillMotion {
    static final float HELD = 78f/56f;
    float x, scaleX=1, scaleY=1, pressure;
    boolean touching;
    // The lens stays raised while the selection travels, even when
    // Android delivers down and up between two display frames.
    float elevation() { return pressure; }
    float flow() { return speed; }
    private float selected, target, speed, stretch, trip;
    private boolean dragging, lift, retap;
    private long lastMs=-1, awaitingUntil;
    private final Spring position = new Spring(1000,1);
    private final Spring panel = new Spring(300,1);
    private final Spring down = new Spring(1000,1);
    private final Spring width = new Spring(250,.6f);
    private final Spring height = new Spring(250,.7f);

    PillMotion(float initial) {
        x = target = selected = position.value = initial;
    }

    void anchor(float center) {
        selected=target=center;
        awaitingUntil=0;
        settle();
    }

    boolean select(float center) {
        if (selected==center) return false;
        selected=center;
        if (touching || (awaitingUntil!=0 && center!=target)) return false;
        awaitingUntil=0;
        target=center;
        lift=true;
        return true;
    }

    void press(float center) {
        touching=lift=true;
        if ((center-x)*position.velocity<0) position.velocity=0;
        trip=Math.abs(center-x);
        // A tap back to the current tab can race the previous selection.
        retap=awaitingUntil!=0 && center==selected;
        dragging=false;
        awaitingUntil=0;
        target=center;
    }

    float offset() { return panel.value; }

    void drag(float center,float offset) {
        if (!touching) return;
        dragging=true;
        trip=0;
        panel.reset(offset);
        target=center;
    }

    // A drag released over another tab after the app was asked to open it.
    // Travel there like a tap and wait a little longer for the app to confirm.
    void commit(float center,long now) {
        if (!touching) return;
        touching=false;
        dragging=false;
        lift=true;
        trip=Math.abs(center-x);
        target=center;
        awaitingUntil=now+360;
    }

    // The finger's destination, ahead of the spring that follows it.
    float aim() { return target; }

    // The app refused the tab. Return to its actual selection.
    void abandon() {
        if (touching) return;
        awaitingUntil=0;
        target=selected;
    }

    void release(boolean cancelled,long now) {
        if (!touching) return;
        touching=false;
        if (cancelled || dragging) {
            trip=0;
            target=selected;
            if (cancelled) lift=false;
            position.velocity=0;
        } else if (target!=selected || retap) awaitingUntil=now+170;
        dragging=false;
    }

    boolean step(long now,float span,float durationScale) {
        if (!(durationScale>0)) {
            awaitingUntil=0;
            if (!touching) target=selected;
            return settle();
        }
        long start=lastMs<0 ? now-8 : Math.min(lastMs,now);
        lastMs=now;
        // Don't skip the whole trip when the app stalls opening a new page.
        if (trip>0 && lift && now-start<400) start=Math.max(start,now-34);
        float seconds=.001f/durationScale;
        advance((now-start)*seconds,span);
        // Selection is sampled in pre-draw, after this frame's spring step.
        // Let it confirm a late tap before starting any return trip.
        if (awaitingUntil!=0 && now>=awaitingUntil) {
            awaitingUntil=0;
            target=selected;
        }
        float goal=touching ? 1 : 0;
        if (lift==touching && awaitingUntil==0 && position.at(target,.16f) &&
                down.at(goal,.003f) && width.at(goal,.005f) && height.at(goal,.005f)
                && (dragging || panel.at(0,.10f))) return settle();

        pressure=Math.max(0,Math.min(1,down.value));
        return true;
    }

    private void advance(float dt,float span) {
        // Give long jumps a little more time. Finger tracking stays direct.
        float distance=Math.min(1,trip/Math.max(1,span));
        position.step(target,dt*(dragging ? 2.4f : 1-.18f*distance*distance));
        x=position.value;
        float goal=lift ? 1 : 0;
        if (!dragging) panel.step(0,dt);
        // Lift early enough for a one-tab tap to show the lens in transit.
        down.step(goal,dt*(lift ? 1.55f : 1f));

        // The reflection changes direction. The lens stays stretched through a reversal.
        float velocity=position.velocity/(3.2f*Math.max(1,span));
        float travel=Math.max(-1f,Math.min(1f,velocity));
        float blend=1-(float)Math.exp(-dt/.020f);
        speed+=blend*(travel-speed);
        stretch+=blend*(Math.abs(travel)-stretch);
        // Width trails the fast stretch. The slower spring briefly compresses
        // the lens when the leading edge stops, then recovers at the target.
        width.step(goal*(1-.52f*Math.abs(travel)),dt);
        height.step(goal,dt);
        float pull=Math.min(1,1.25f*stretch);
        scaleX=1+(HELD-1)*width.value+.40f*pull;
        scaleY=1+(HELD-1)*height.value-.16f*pull*(1-.75f*height.value);
        // Keep a short tap inflated for the journey, including down/up in one frame.
        if (!touching && Math.abs(target-x)<span*.025f && down.value>.76f) lift=false;
    }

    private boolean settle() {
        lastMs=-1;
        speed=stretch=trip=0;
        lift=touching;
        x=target;
        position.reset(target);
        if (!dragging) panel.reset(0);
        pressure=touching ? 1 : 0;
        down.reset(pressure);
        width.reset(pressure);
        height.reset(pressure);
        scaleX=scaleY=touching ? HELD : 1;
        return false;
    }

    // Analytic spring solution for both critical and underdamped axes.
    private static final class Spring {
        final float stiffness, decay, angular;
        float value,velocity;
        Spring(float k,float damping) {
            stiffness=k;
            decay=(float)Math.sqrt(k)*damping;
            angular=damping==1 ? 0 : (float)Math.sqrt(k-decay*decay);
        }
        void step(float target,float dt) {
            float x=value-target;
            float exp=(float)Math.exp(-decay*dt);
            float cos=angular==0 ? 1 : (float)Math.cos(angular*dt);
            float sin=angular==0 ? dt : (float)Math.sin(angular*dt)/angular;
            value=target+exp*(x*cos+(velocity+decay*x)*sin);
            velocity=exp*(velocity*cos-(decay*velocity+stiffness*x)*sin);
        }
        boolean at(float target,float epsilon) {
            return Math.abs(value-target)<epsilon && Math.abs(velocity)<epsilon*24;
        }
        void reset(float target) { value=target; velocity=0; }
    }
}

package dev.glassnav;
public class TapStress {
    // Host only, exercise the same spring integrator with synthetic frame timestamps.
    public static void main(String[] args) {
        int sequences=0;
        for(int hz:new int[]{60,90,120,144}) {
            for(float scale:new float[]{0f,.5f,1f,2f}) {
                for(int n=2;n<=6;n++) {
                    PillMotion p=new PillMotion(540f/n);
                    float slot=1080f/n,span=slot*(n-1),center=slot/2;
                    long now=0;
                    for(int k=0;k<80;k++) {
                        center=slot*(.5f+((k*7+3)%n));
                        boolean drag=k%4==0, cancelled=k%5==0;
                        p.press(center);
                        long start=now;
                        for(int j=0;j<hz/10+1;j++){
                            now=start+Math.round(j*1000f/hz);
                            if(drag && j>0) p.drag(slot*.5f+span*j/(hz/10f+1),3.8f);
                            p.step(now,span,scale);
                            assert p.elevation()>=0 && p.elevation()<=1;
                            assert Math.abs(p.flow())<=1 && (scale!=0 || p.flow()==0);
                            assert Float.isFinite(p.x) && p.x>-10 && p.x<1090;
                            assert p.scaleX>0 && p.scaleY>0 && p.scaleY<=1.5f;
                        }
                        p.release(cancelled,now);
                        if(!cancelled) p.select(center);
                        now+=Math.round(1000f/hz);
                        p.step(now,span,scale);
                        sequences++;
                    }
                    center=slot*.5f;
                    p.select(center);
                    for(int j=0;j<4*hz;j++) p.step(now+Math.round(j*1000f/hz),span,scale);
                    assert !p.touching && p.x==center && p.elevation()==0 && p.scaleX==1 && p.scaleY==1;
                }
            }
            System.out.println("Synthetic cadence passed at "+hz+" Hz");
        }
        System.out.println(sequences+" gestures");
    }
}

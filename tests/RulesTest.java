package dev.glassnav;

public class RulesTest {
    public static void main(String[] args) {
        assert NavRules.matches(4, 1, false, .95f, 64, 24, 1);
        assert NavRules.matches(5, 0, true, 1, 80, 0, 1.8f);
        assert NavRules.matches(2, 1, true, 1, 48, 0, 1);
        assert !NavRules.matches(4, 1, false, 1, 56, 450, 1); // top tabs
        assert !NavRules.matches(4, 0, false, 1, 60, 24, 1); // actions
        assert !NavRules.matches(4, 2, false, 1, 60, 24, 1);
        assert !NavRules.matches(4, 1, false, .38f, 60, 24, 1);
        assert !NavRules.matches(3, 1, false, 1, 60, 24, 2);
        assert !NavRules.matches(3, 1, false, 1, 150, 24, 1);
        assert !NavRules.matches(7, 1, true, 1, 56, 24, 1);
        assert NavRules.matches(5, 1, true, .86f, 38, 22, 1);
        assert !NavRules.matches(5, 1, false, .86f, 38, 22, 1);
        assert !NavRules.matches(4, 1, false, 1.40f, 60, 24, 1); // horizontally scrolling row
        assert !NavRules.matches(5, 2, true, .86f, 48, 22, 1);
        assert !NavRules.matches(5, 1, true, .86f, 48, -25, 1); // sliding off screen
        assert NavRules.selection(4, 1, 2) == 4;
        assert NavRules.selection(0, 4, 1) == 4;
        assert NavRules.selection(0, 0, 1) == 1;
        assert NavRules.confirmed(0, 2) == 2;
        assert NavRules.confirmed(5, 2) == 2;
        assert NavRules.confirmed(5, -1) == -1;
        assert NavRules.confirmed(1, 2) == 0;
        assert NavRules.confirmed(16, 0) == 4;
        assert NavRules.matches(5, 1, true, 944f/1080, 48, 19, 1.01f,56);
        assert NavRules.matches(4, 1, true, 1, 64, 69, 1,72);
        assert !NavRules.matches(4, 1, true, 1, 64, 80, 1,72);
        assert NavRules.matches(4,1,false,650f/1080,48,40,1);
        assert !NavRules.matches(4,0,true,650f/1080,48,40,1);
        assert !NavRules.matches(4,1,false,.60f,48,40,1.25f);
        assert !NavRules.matches(2,1,true,.60f,48,40,1);
        assert !NavRules.matches(4,1,true,.55f,48,40,1);
        assert !NavRules.matches(4,1,false,.60f,102,40,1);
        assert NavRules.tabPair(1,2,1,1057f/1080,80,529f/528);
        assert !NavRules.tabPair(2,1,1,1,80,1);
        assert !NavRules.tabPair(1,2,0,1,80,1);
        assert !NavRules.tabPair(1,2,1,.72f,80,1);
        assert !NavRules.tabPair(1,2,1,1,40,1);
        assert !NavRules.tabPair(1,2,1,1,80,1.4f);
        assert NavRules.slotHeight(226,225,2272,2340);
        assert NavRules.slotHeight(16,225,2340,2340);
        assert !NavRules.slotHeight(165,225,2272,2340);
        assert !NavRules.slotHeight(0,225,2340,2340);
        assert !NavRules.slotHeight(244,225,2340,2340);
        assert NavRules.bottomSlot(0,135f/1080,.25f,58,14,14);
        assert NavRules.bottomSlot(3,945f/1080,.25f,58,14,14);
        assert !NavRules.bottomSlot(3,945f/1080,.25f,56,71,14); // transport controls
        assert !NavRules.bottomSlot(3,.75f,.25f,56,14,14);
        assert !NavRules.bottomSlot(1,.375f,.12f,56,14,14);
        assert !NavRules.bottomSlot(2,.625f,.25f,31,14,14);
        assert NavRules.labelLevel(0xffffffff)==255 && NavRules.labelLevel(0xffbcbcbc)==188;
        assert NavRules.labelLevel(0xff72cd8d)<0 && NavRules.labelLevel(0x77ffffff)<0;
        assert NavRules.labelLevel(0xaaffffff)==170;
        assert NavRules.destination(0,-1,true,false) && NavRules.destination(2,-1,true,false);
        assert !NavRules.destination(3,-1,true,false) && !NavRules.destination(0,-1,true,true);
        assert NavRules.destination(3,-1,true,true);
        assert !NavRules.destination(0,0,true,false) && NavRules.destination(3,0,true,false);
        assert !NavRules.destination(3,3,false,false);
        assert NavRules.destination(3,-1,false,false);
        System.out.println("58 detection checks passed");
    }
}

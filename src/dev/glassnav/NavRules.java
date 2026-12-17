package dev.glassnav;

final class NavRules {
    static final float MIN_STRIP=.58f;
    // A two-item Compose NavigationBar can publish generic Views with
    // selection only on the parent collection's children.
    static boolean tabPair(int rows,int columns,int selected,float width,float height,float ratio) {
        return rows==1 && columns==2 && selected==1 && width>=.86f
                && height>=48 && height<=96 && ratio<=1.12f;
    }

    // Android rounds translated edges independently. During a slide, some
    // providers truncate the last visible slot at the window bottom.
    static boolean slotHeight(int height,int original,int bottom,int windowBottom) {
        return Math.abs(height-original)<=1 ||
                (height>0 && height<original && Math.abs(bottom-windowBottom)<=1);
    }
    // A trailing Create button can share the full row with three tabs.
    // The player controls one row above it must not be pulled into the bar.
    static boolean bottomSlot(int index,float center,float width,float heightDp,float gapDp,float insetDp) {
        return Math.abs(center-(index+.5f)/4)<=.035f && width>=.19f && width<=.28f
                && heightDp>=42 && heightDp<=80 && gapDp>=-2 && gapDp<=Math.max(28,insetDp+12);
    }

    // Require one white label and three similar neutral gray labels.
    static int labelLevel(int color) {
        int r=(color>>16)&255,g=(color>>8)&255,b=color&255;
        if ((color>>>24)<120 || Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>16) return -1;
        return Math.round((r+g+b)*(color>>>24)/765f);
    }

    static boolean destination(int slot,int action,boolean music,boolean rtl) {
        // Spotify can expose four generic controls with no explicit Create role.
        if (action>=0) return slot!=action;
        return !music || (slot>=0 && slot<4 && slot!=(rtl ? 0 : 3));
    }

    // A checked Material tab can coexist with an old activated tab during a transition.
    static int selection(int checked, int selected, int activated) {
        return checked != 0 ? checked : selected != 0 ? selected : activated;
    }

    // Transitions can expose both old and new tabs, or neither. Preserve the last clear choice.
    static int confirmed(int mask, int previous) {
        return Integer.bitCount(mask) == 1 ? Integer.numberOfTrailingZeros(mask) : previous;
    }

    static boolean matches(int count, int selected, boolean hint, float widthFraction,
                           float heightDp, float gapDp, float spacingRatio) {
        return matches(count, selected, hint, widthFraction, heightDp, gapDp, spacingRatio, 56);
    }

    static boolean matches(int count,int selected,boolean hint,float widthFraction,
                           float heightDp,float gapDp,float spacingRatio,float maxGap) {
        // A compact strip can share its row with a separate action button.
        // Require a definite selection and near-equal slots before narrowing the search.
        boolean compact = count>=3 && selected==1 && heightDp>=44 && heightDp<=84
                && spacingRatio<=1.12f;
        return count >= (hint ? 2 : 3) && count <= 6
                && (selected == 1 || (hint && selected == 0))
                && widthFraction >= (compact ? MIN_STRIP : .66f) && widthFraction <= 1.02f
                && heightDp >= (hint && selected == 1 ? 36 : 40) && heightDp <= 114
                && gapDp >= -8 && gapDp <= maxGap && spacingRatio <= (hint ? 2.15f : 1.48f);
    }
}

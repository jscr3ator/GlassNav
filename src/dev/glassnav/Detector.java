package dev.glassnav;

import android.content.res.Resources;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.AbsListView;
import android.widget.Checkable;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.SeekBar;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

final class Detector {
    static final class Target {
        final View host;
        final View[] buttons; // null on a virtual tab strip
        final Rect area;
        final float[] centers;
        int current;
        private final ViewGroup row;
        private final VirtualRow nodes;
        private final int childCount, hidden;
        final boolean tabRoles;
        private boolean colorSelection;
        boolean musicRow;
        boolean roomForLift() {
            return !colorSelection && !playerTabs() && !"com.spotify.music".equals(host.getContext().getPackageName());
        }
        private final boolean recycled;
        private final Rect[] slots;
        private final int origin, hostOffset;
        private final Rect probe=new Rect();
        Target(View host, ViewGroup row, View[] buttons, VirtualRow nodes, Rect area, float[] centers, int current, boolean tabRoles) {
            this.host = host; this.buttons = buttons; this.area = area;
            this.centers = centers; this.current = current;
            this.row = row; this.nodes = nodes;
            this.tabRoles=tabRoles;
            recycled=row!=null && recycler(row);
            origin=area.top;
            hostOffset=nodes==null ? 0 : origin-bounds(host).top;
            childCount = row == null ? 0 : row.getChildCount();
            int mask=0;
            for (int i=0;i<childCount;i++) if (!visibleButton(row.getChildAt(i))) mask|=1<<i;
            hidden=mask;
            slots = buttons == null ? null : new Rect[buttons.length];
            if (slots != null) for (int i=0; i<slots.length; i++) {
                View b = buttons[i];
                slots[i] = new Rect(b.getLeft(), b.getTop(), b.getRight(), b.getBottom());
                if (row!=host) slots[i].offset(row.getLeft(),row.getTop());
            }
        }
        boolean virtual() { return buttons == null; }
        boolean playerTabs() {
            return musicRow || (virtual() && nodes.player);
        }
        private int sidePad;
        boolean hit(int x,int y) {
            return area.contains(x,y) && x>=area.left+sidePad && x<area.right-sidePad;
        }
        boolean navigationOnly() { return virtual() && nodes.only; }

        // A small Compose host moves with its parent. A row inside a full
        // Compose scene moves independently. Ask only its first known ID.
        void followVirtual(int[] xy,int bottom) {
            if (host.getHeight()<=2*area.height()) {
                host.getLocationOnScreen(xy);
                area.offsetTo(area.left,xy[1]+hostOffset);
                return;
            }
            try {
                AccessibilityNodeProvider p=host.getAccessibilityNodeProvider();
                AccessibilityNodeInfo n=p==null ? null : p.createAccessibilityNodeInfo(nodes.ids[0]);
                if (n!=null) n.getBoundsInScreen(probe);
                if (n==null || !n.isVisibleToUser() || probe.isEmpty()) {
                    if (area.bottom>bottom) area.offsetTo(area.left,bottom);
                    return;
                }
                Rect first=nodes.bounds[0];
                int y=origin+probe.top-first.top;
                if (first.left==probe.left && first.right==probe.right && y>=origin-area.height()/2
                        && NavRules.slotHeight(probe.height(),first.height(),probe.bottom,bottom))
                    area.offsetTo(area.left,y);
            } catch (RuntimeException ignored) { /* ordinary scan will verify the provider */ }
        }

        boolean atRest() { return area.top==origin && host.getHeight()>2*area.height(); }

        boolean sliding(int bottom) {
            return virtual() && area.bottom>bottom && area.top>origin;
        }
        boolean sameLayout() {
            int x=row==host ? 0 : row.getLeft(), y=row==host ? 0 : row.getTop();
            for (int i=0; i<slots.length; i++) {
                Rect r=slots[i];
                View b=buttons[i];
                if (r.left!=b.getLeft()+x || r.top!=b.getTop()+y ||
                        r.right!=b.getRight()+x || r.bottom!=b.getBottom()+y) return false;
            }
            return true;
        }
        boolean buttonsAttached() {
            if (virtual()) return true;
            if (recycled && scrolls(row)) return false;
            if ((row != host && row.getParent() != host) || row.getVisibility() != View.VISIBLE || row.getAlpha()<=0
                    || row.getChildCount() != childCount) return false;
            for (View b : buttons)
                if (b.getParent()!=row || !visibleButton(b)) return false;
            // INVISIBLE slots can reappear without moving any other button.
            for (int mask=hidden;mask!=0;mask&=mask-1)
                if (visibleButton(row.getChildAt(Integer.numberOfTrailingZeros(mask)))) return false;
            return true;
        }
        // A number of icon bars wrap each actual control in a non-clickable slot.
        static View control(View slot) {
            // A music strip can have both a layout cell and a badge
            // container around the button. Follow only full-size wrappers.
            View v=slot;
            for (int depth=0;depth<2 && v instanceof ViewGroup group;depth++) {
                if (v.isClickable() || v.isFocusable() || v instanceof Checkable || group.getChildCount()!=1) break;
                View child=group.getChildAt(0);
                if (!child.isShown() || child.getAlpha()<=0 || child.getWidth()<v.getWidth()*.68f ||
                        child.getHeight()<v.getHeight()*.68f) break;
                v=child;
            }
            return v;
        }
        int active() {
            if (!virtual() && !tabRoles) {
                int mask=nativeMask(buttons);
                if (mask==0 && colorSelection) mask=Indicators.brightLabel(buttons);
                current=NavRules.confirmed(mask,current);
            }
            return current;
        }
        // Only switch to a slot the strip itself treats as a destination.
        boolean selectable(int slot) {
            if (slot<0 || slot>=centers.length) return false;
            return NavRules.destination(slot,virtual() ? nodes.action : -1,musicRow,
                    host.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL);
        }

        // Compose may put Role.Button on a synthetic child of a generic
        // clickable View. Inspect only the drag destination, never each frame.
        private static boolean allowsDrag(AccessibilityNodeProvider provider,
                                          AccessibilityNodeInfo item) throws ReflectiveOperationException {
            if (isTab(item)) return true;
            if (!item.isClickable() || "android.widget.Button".equals(item.getClassName())) return false;
            int count=item.getChildCount();
            if (count>8) return false;
            for (int i=count-1;i>=0;i--) {
                AccessibilityNodeInfo child=provider.createAccessibilityNodeInfo(childId(item,i));
                if (child==null || "android.widget.Button".equals(child.getClassName())) return false;
            }
            return true;
        }

        // Open a tab the way an accessibility service would. The app still
        // decides whether it navigates. Never synthesize touch events.
        boolean click(int slot) {
            try {
                if (!selectable(slot) || !host.isShown() || !host.isEnabled()
                        || host.getAlpha()<=0 || !buttonsAttached()) return false;
                if (virtual()) {
                    AccessibilityNodeProvider p=host.getAccessibilityNodeProvider();
                    if (p==null) return false;
                    // Recomposition can replace a destination before the posted click.
                    AccessibilityNodeInfo parent=p.createAccessibilityNodeInfo(nodes.parent);
                    if (parent==null || parent.getChildCount()!=nodes.count
                            || childId(parent,nodes.positions[slot])!=nodes.ids[slot]) return false;
                    AccessibilityNodeInfo item=p.createAccessibilityNodeInfo(nodes.ids[slot]);
                    return item!=null && item.isEnabled() && item.isVisibleToUser() && !item.isEditable()
                            && !item.isScrollable() && (nodes.action<0 || isTab(item)) && allowsDrag(p,item)
                            && p.performAction(nodes.ids[slot],AccessibilityNodeInfo.ACTION_CLICK,null);
                }
                View cell=buttons[slot], v=control(cell);
                if (!cell.isEnabled() || !v.isEnabled()) return false;
                if (v.isClickable() && v.performClick()) return true;
                if (cell!=v && cell.isClickable() && cell.performClick()) return true;
                return v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK,null);
            } catch (ReflectiveOperationException | RuntimeException e) { return false; }
        }

        boolean refreshRoles() {
            int mask=roleMask(buttons);
            if (mask<0) return false;
            if (mask==0 && colorSelection) mask=Indicators.brightLabel(buttons);
            current=NavRules.confirmed(mask,current);
            return true;
        }
    }

    private static int nativeMask(View[] buttons) {
        int checked = 0, selected = 0, activated = 0;
        for (int i=0; i<buttons.length; i++) {
            View b = Target.control(buttons[i]);
            if (b instanceof Checkable && ((Checkable)b).isChecked()) checked |= 1 << i;
            if (b.isSelected() || buttons[i].isSelected()) selected |= 1 << i;
            if (b.isActivated() || buttons[i].isActivated()) activated |= 1 << i;
        }
        return NavRules.selection(checked, selected, activated);
    }

    // Flutter and similar engines draw the whole screen on a SurfaceView or
    // TextureView and only describe the tabs to accessibility. A capsule
    // would cover pixels GlassNav cannot copy, leaving an empty bar.
    static boolean drawnElsewhere(Target t) {
        if (!t.virtual()) return false;
        if (t.host.getClass().getName().startsWith("io.flutter.")) return true;
        return surfaceUnder(t.host,t.area,0,new int[]{64});
    }
    private static boolean surfaceUnder(View v,Rect area,int depth,int[] budget) {
        if (--budget[0]<0 || v.getVisibility()!=View.VISIBLE || v.getAlpha()<=0 || depth>8) return false;
        if (v instanceof android.view.SurfaceView || v instanceof android.view.TextureView)
            return Rect.intersects(bounds(v),area);
        if (v instanceof ViewGroup group)
            for (int i=0;i<group.getChildCount() && budget[0]>0;i++)
                if (surfaceUnder(group.getChildAt(i),area,depth+1,budget)) return true;
        return false;
    }

    // Some native frameworks put both role and selection on the accessibility
    // delegate. Require every control to declare a tab. Never inspect its text.
    private static int roleMask(View[] buttons) {
        int selected=0;
        try {
            for (int i=0;i<buttons.length;i++) {
                View action=Target.control(buttons[i]);
                if (action.getAccessibilityDelegate()==null &&
                        !"android.app.ActionBar$Tab".equals(action.getAccessibilityClassName())) return -1;
                AccessibilityNodeInfo info=action.createAccessibilityNodeInfo();
                if (info==null || !isTab(info) || info.isEditable() || info.isScrollable()) return -1;
                if (info.isSelected() || info.isChecked()) selected |= 1 << i;
            }
        } catch (RuntimeException ignored) { return -1; }
        return selected;
    }

    // Keep only node IDs and their positions, never provider-owned accessibility nodes.
    private static final class VirtualRow {
        final int parent, count;
        final int[] ids, positions;
        final Rect[] bounds;
        final boolean only;
        int action=-1;
        boolean player;
        VirtualRow(int parent, int count, int size, boolean singlePath) {
            only=singlePath && count==size;
            this.parent = parent; this.count = count;
            ids = new int[size]; positions = new int[size]; bounds = new Rect[size];
        }
    }
    private static final class Item {
        final Rect rect;
        final View view;
        final int id, position;
        final boolean selected, tab;
        Item(Rect rect, View view, int id, int position, boolean selected, boolean tab) {
            this.rect = rect; this.view = view; this.id = id; this.position = position;
            this.selected = selected; this.tab = tab;
        }
    }

    private final float dp;
    private final Rect screen;
    private final float maxGap, insetDp;
    private final boolean spotify;
    private final int[] xy = new int[2];
    private final ArrayList<View> hosts = new ArrayList<>();
    private int budget = 220;
    private int virtualBudget;
    private static final Method CHILD_ID = childId();
    private static Method childId() {
        try {
            Method method = AccessibilityNodeInfo.class.getDeclaredMethod("getChildId", int.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException | RuntimeException e) { return null; }
    }

    Detector(View root) {
        dp = root.getResources().getDisplayMetrics().density;
        screen = bounds(root, xy);
        android.view.WindowInsets insets=root.getRootWindowInsets();
        int nav=insets==null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        insetDp=nav/dp;
        maxGap=Math.min(88,Math.max(56,insetDp+24));
        spotify="com.spotify.music".equals(root.getContext().getPackageName());
    }

    static Rect bounds(View view) { return bounds(view, new int[2]); }
    private static Rect bounds(View view, int[] location) {
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0]+view.getWidth(), location[1]+view.getHeight());
    }

    private static boolean named(View view) {
        String id = "";
        if (view.getId() != View.NO_ID) {
            try { id = view.getResources().getResourceEntryName(view.getId()); }
            catch (Resources.NotFoundException ignored) {}
        }
        String name = (view.getClass().getSimpleName() + " " + id).toLowerCase(Locale.ROOT).replace("_","");
        return name.contains("bottomnav") || name.contains("navigationbar") || name.contains("bottomtab")
                || name.contains("tabbar") || name.contains("pivotbar") || name.contains("tabstrip")
                || name.endsWith(" navbar") || name.contains("tablayout") || name.contains("navbarcontainer") || name.contains("bottommenu") || name.contains("navigationmenu");
    }

    Target find(View v) {
        // A native tab row often sits above a large Compose feed. Check native rows first.
        Target nativeRow = findNative(v, 0);
        if (nativeRow != null) return nativeRow;
        // Count live providers once so two large overlays cannot consume
        // the whole search before we reach the navigation layer.
        ArrayList<AccessibilityNodeProvider> providers=new ArrayList<>();
        int live=0;
        for (View host:hosts) {
            try {
                AccessibilityNodeProvider p=host.getAccessibilityNodeProvider();
                if (p!=null) {
                    hosts.set(live++,host);
                    providers.add(p);
                }
            } catch (RuntimeException ignored) { /* unrecognized provider */ }
        }
        int remaining=64;
        for (int pass=0; pass<2 && remaining>0; pass++) {
            for (int i=0;i<providers.size() && remaining>0;i++) {
                View host=hosts.get(i);
                if ((host.getHeight()<=160*dp)!=(pass==0)) continue;
                AccessibilityNodeProvider p=providers.get(i);
                int limit=Math.min(48,remaining/Math.min(4,live--));
                virtualBudget=limit;
                try {
                    Target t=virtual(host,p,p.createAccessibilityNodeInfo(View.NO_ID),View.NO_ID,0,true);
                    if (t!=null) return t;
                } catch (ReflectiveOperationException | RuntimeException ignored) { /* unrecognized provider */ }
                remaining-=limit-Math.max(0,virtualBudget);
            }
        }
        return null;
    }

    private static boolean recycler(View row) {
        return row.getClass().getName().contains("RecyclerView");
    }

    private static boolean scrolls(View row) {
        return row.canScrollHorizontally(-1) || row.canScrollHorizontally(1)
                || row.canScrollVertically(-1) || row.canScrollVertically(1);
    }

    private Target findNative(View v, int depth) {
        if (--budget < 0 || depth > 32 || v.getVisibility() != View.VISIBLE
                || v.getAlpha() < .35f || v.getWidth() < screen.width()*NavRules.MIN_STRIP || v.getHeight() < 36*dp) return null;
        v.getLocationOnScreen(xy);
        if (xy[1]+v.getHeight() < screen.bottom-maxGap*dp || xy[1] > screen.bottom-34*dp) return null;
        // A custom Canvas can expose virtual tabs without any child Views.
        // Only probe short, wide controls. Never sample a separate video surface.
        if (!(v instanceof ViewGroup group)) {
            if (CHILD_ID!=null && v.getHeight()<=160*dp
                    && !(v instanceof android.view.SurfaceView) && !(v instanceof android.view.TextureView)
                    && !(v instanceof android.widget.TextView)) hosts.add(v);
            return null;
        }
        String type = v.getClass().getName();
        if (v instanceof android.webkit.WebView || v instanceof AbsListView || v instanceof ScrollView
                || type.contains("WebView") || type.contains("ListView")) return null;
        int count = group.getChildCount();
        // A fixed adapter row can be navigation. Never search the contents of
        // a list or apply a lens to the visible fraction of a carousel.
        if (recycler(group)) {
            if (count<3 || count>6 || group.getHeight()>114*dp || scrolls(group)) return null;
            Target fixed=standard(group,group,false);
            return fixed!=null && fixed.buttons.length==count && fixed.current>=0 ? fixed : null;
        }
        if (group.getHeight() <= 160*dp && count >= 1 && count <= 10) {
            boolean hint = named(group);
            Target t = standard(group, group, hint);
            if (t == null && hint && count == 1 && group.getChildAt(0) instanceof ViewGroup)
                t = standard(group, (ViewGroup)group.getChildAt(0), true);
            if (t != null) return t;
        }
        for (int i=count-1; i >= Math.max(0,count-96) && budget > 0; i--) {
            Target t = findNative(group.getChildAt(i), depth+1);
            if (t != null) return t;
        }
        // Obfuscated Compose views can gain more children after onboarding.
        // Ask the eligible groups for their provider only if native detection fails.
        if (CHILD_ID != null) hosts.add(group);
        return null;
    }

    Target refresh(Target old) {
        if (!old.host.isShown() || old.host.getAlpha() < .35f || !old.buttonsAttached()) return null;
        if (!old.virtual()) return standard(old.host, old.row, named(old.host));
        // A virtual ID can be replaced or reused after recomposition. Verify parent membership first.
        try {
            AccessibilityNodeProvider p = old.host.getAccessibilityNodeProvider();
            if (p == null) return null;
            VirtualRow nodes = old.nodes;
            AccessibilityNodeInfo parent = p.createAccessibilityNodeInfo(nodes.parent);
            if (parent == null || parent.getChildCount() != nodes.count) return null;
            Rect b = new Rect();
            int mask = 0;
            for (int i=0; i<nodes.ids.length; i++) {
                int pos = nodes.positions[i], id = nodes.ids[i];
                if (childId(parent,pos) != id) return null;
                AccessibilityNodeInfo n = p.createAccessibilityNodeInfo(id);
                if (n==null) return null;
                // The action at the end is deliberately not a tab. Do not
                // restart a full search each time the cached row is checked.
                if (i==nodes.action) {
                    if (!n.isClickable() || isTab(n) || n.isSelected()) return null;
                } else if ((nodes.action>=0 || !(old.host instanceof ViewGroup)) && !isTab(n)) return null;
                n.getBoundsInScreen(b);
                Rect slot=nodes.bounds[i];
                if (slot.left!=b.left || slot.right!=b.right ||
                        Math.abs(b.top-slot.top-(old.area.top-old.origin))>1 ||
                        !NavRules.slotHeight(b.height(),slot.height(),b.bottom,screen.bottom) ||
                        !virtualButton(n,b)) return null;
                if (n.isSelected() || (isTab(n) && n.isChecked())) mask |= 1 << i;
            }
            old.current = NavRules.confirmed(mask, old.current);
            return old;
        } catch (ReflectiveOperationException | RuntimeException ignored) { return null; }
    }

    private static boolean visibleButton(View v) {
        return v.getVisibility()==View.VISIBLE && v.getAlpha()>0 && v.getWidth()>0 && v.getHeight()>0;
    }

    private Target standard(View host, ViewGroup row, boolean hint) {
        if (row.getChildCount()<2 || row.getChildCount()>10 || !visibleButton(row)) return null;
        ArrayList<Item> items = new ArrayList<>(6);
        for (int i=0; i<row.getChildCount(); i++) {
            View child = row.getChildAt(i);
            if (!visibleButton(child) || child.getWidth()<28*dp) continue;
            View action=Target.control(child);
            if (action instanceof EditText || action instanceof SeekBar || action instanceof CompoundButton) return null;
            if (!action.isClickable() && !action.isFocusable() && !(action instanceof Checkable)) continue;
            items.add(new Item(bounds(child,xy),child,0,0,false,false));
        }
        return row(host,row,items,hint,null);
    }

    private static int childId(AccessibilityNodeInfo parent, int index) throws ReflectiveOperationException {
        return (int)((Long)CHILD_ID.invoke(parent,index) >> 32);
    }
    private static boolean isTab(AccessibilityNodeInfo n) {
        return "android.app.ActionBar$Tab".equals(n.getClassName());
    }
    private boolean virtualButton(AccessibilityNodeInfo n, Rect b) {
        return n.isVisibleToUser() && b.height()>=36*dp && b.height()<=115*dp && b.width()>=30*dp && b.width()<=screen.width()*.55f
                && b.bottom>=screen.bottom-maxGap*dp && b.top<=screen.bottom-34*dp
                && !n.isEditable() && !n.isScrollable() && (isTab(n) || n.isClickable() || n.isSelected());
    }

    // Only geometry, role and selection. Skip the contents of scrolling feed nodes.
    private Target virtual(View host, AccessibilityNodeProvider p, AccessibilityNodeInfo n,
                           int parentId, int depth, boolean singlePath) throws ReflectiveOperationException {
        if (n==null || depth>8 || virtualBudget<=0) return null;
        ArrayList<Item> items = new ArrayList<>(6);
        boolean onlyChild=singlePath && n.getChildCount()==1;
        int controls=0,controlsBottom=0;
        ArrayList<AccessibilityNodeInfo> containers = new ArrayList<>();
        ArrayList<Integer> parents = new ArrayList<>();
        for (int i=n.getChildCount()-1; i>=0 && virtualBudget-- > 0; i--) {
            int id = childId(n,i);
            if (id==Integer.MAX_VALUE || id==View.NO_ID) continue;
            AccessibilityNodeInfo child = p.createAccessibilityNodeInfo(id);
            if (child==null || child.isScrollable()) continue;
            Rect b = new Rect();
            child.getBoundsInScreen(b);
            // Transport buttons often have generic roles. Use their shared
            // baseline just above the tabs, without inspecting labels.
            if (child.isClickable() && b.bottom<screen.bottom-maxGap*dp
                    && b.bottom>=screen.bottom-140*dp && b.height()>=32*dp && b.height()<=64*dp
                    && b.width()>=32*dp && b.width()<=64*dp) {
                if (Math.abs(controlsBottom-b.bottom)>3*dp) controls=0;
                controlsBottom=b.bottom;
                controls++;
            }
            if (b.bottom < screen.bottom-maxGap*dp || b.top > screen.bottom-34*dp) continue;
            if (child.getChildCount()>0 && b.width() >= screen.width()*NavRules.MIN_STRIP) {
                if (b.height()<=160*dp) {
                    Target t = virtual(host,p,child,id,depth+1,onlyChild);
                    if (t != null) return t;
                } else {
                    containers.add(child);
                    parents.add(id);
                }
            } else if (virtualButton(child,b)) {
                boolean tab = isTab(child);
                items.add(new Item(b,null,id,i,child.isSelected() || (tab && child.isChecked()),tab));
            }
        }
        boolean player=controls>=2 && !items.isEmpty() && items.get(0).rect.top>=controlsBottom
                && items.get(0).rect.top-controlsBottom<=24*dp;
        int roles = 0;
        for (Item item : items) if (item.tab) roles++;
        // Removing a trailing action first leaves three off-center tabs.
        // Retain it only when the four controls form one aligned bottom row.
        if (roles==3 && items.size()==4 && fourSlots(items)
                && (!items.get(3).tab || !items.get(0).tab)) {
            int action=items.get(0).tab ? 3 : 0;
            AccessibilityNodeInfo button=p.createAccessibilityNodeInfo(items.get(action).id);
            if (button!=null && button.isClickable() && !button.isSelected()) {
                VirtualRow mixed=new VirtualRow(parentId,n.getChildCount(),4,singlePath);
                mixed.action=action;
                mixed.player=player;
                Target t=row(host,null,items,true,mixed);
                if (t!=null) return t;
            }
        }
        if (!(host instanceof ViewGroup) && (roles<2 || roles!=items.size())) return null;
        if (roles >= 2) items.removeIf(item -> !item.tab);
        if (items.size()>=2 && items.size()<=6) {
            VirtualRow nodes = new VirtualRow(parentId,n.getChildCount(),items.size(),singlePath);
            nodes.player=player;
            boolean hint=roles>=2 || (spotify && fourSlots(items));
            if (!hint && items.size()==2 && n.getChildCount()==2) {
                AccessibilityNodeInfo.CollectionInfo group=n.getCollectionInfo();
                if (group!=null) {
                    Item a=items.get(0), b=items.get(1);
                    int wa=a.rect.width(), wb=b.rect.width();
                    hint=NavRules.tabPair(group.getRowCount(),group.getColumnCount(),
                            (a.selected?1:0)+(b.selected?1:0),(wa+wb)/(float)screen.width(),
                            Math.min(a.rect.height(),b.rect.height())/dp,
                            Math.max(wa,wb)/(float)Math.min(wa,wb));
                }
            }
            Target t = row(host,null,items,hint,nodes);
            if (t != null) return t;
        }
        for (int i=0; i<containers.size() && virtualBudget>0; i++) {
            Target t = virtual(host,p,containers.get(i),parents.get(i),depth+1,onlyChild);
            if (t != null) return t;
        }
        return null;
    }

    private boolean fourSlots(ArrayList<Item> items) {
        if (items.size()!=4) return false;
        items.sort(Comparator.comparingInt(item -> item.rect.left));
        for (int i=0;i<4;i++) {
            Rect r=items.get(i).rect;
            if (!NavRules.bottomSlot(i,(r.exactCenterX()-screen.left)/screen.width(),
                    r.width()/(float)screen.width(),r.height()/dp,(screen.bottom-r.bottom)/dp,insetDp)) return false;
        }
        return true;
    }

    private Target row(View host, ViewGroup row, ArrayList<Item> items, boolean hint, VirtualRow nodes) {
        int count = items.size();
        if (count<2 || count>6 || !(host.getParent() instanceof ViewGroup)) return null;
        items.sort(Comparator.comparingInt(item -> item.rect.left));
        Rect area = new Rect();
        int mask = 0;
        float min = Float.MAX_VALUE, max = 0;
        float[] centers = new float[count];
        View[] buttons = nodes != null ? null : new View[count];
        for (int i=0; i<count; i++) {
            Item item = items.get(i);
            if (Math.abs(item.rect.centerY() - items.get(0).rect.centerY()) > 9*dp) return null;
            if (i>0 && item.rect.left + 3*dp < items.get(i-1).rect.right) return null;
            if (nodes!=null) {
                nodes.ids[i] = item.id;
                nodes.positions[i] = item.position;
                nodes.bounds[i] = item.rect;
                if (item.selected) mask |= 1 << i;
            } else buttons[i] = item.view;
            area.union(item.rect);
            centers[i] = item.rect.exactCenterX() - items.get(0).rect.left;
            min = Math.min(min,item.rect.width());
            max = Math.max(max,item.rect.width());
        }
        boolean tabRoles=false;
        boolean musicRow=spotify && fourSlots(items);
        boolean colorSelection=false;
        if (buttons != null) {
            mask=nativeMask(buttons);
            if (mask==0) {
                int roles=roleMask(buttons);
                if (roles>=0) {
                    mask=roles;
                    hint=tabRoles=true;
                }
            }
            // A vector drawn by a custom View need not have an ImageView.
            // Native state wins over color, including delegated semantics.
            if (musicRow || (hint && host==row && fourSlots(items))) {
                hint=true;
                colorSelection=musicRow || mask==0;
                if (mask==0) mask=Indicators.brightLabel(buttons);
            }
        }
        if (!(host instanceof ViewGroup) && Integer.bitCount(mask)!=1) return null;
        if (!NavRules.matches(count, Integer.bitCount(mask), hint, area.width()/(float)screen.width(),
                area.height()/dp, (screen.bottom-area.bottom)/dp, max/min,maxGap)) return null;
        if (Math.abs(area.centerX() - screen.centerX()) > screen.width()*.11f) return null;
        // Compact rows often have room above and below their 48dp buttons.
        // Expand symmetrically inside that padding, keeping the hit centers fixed.
        if (buttons!=null && area.height()<56*dp) {
            Rect outer=bounds(host,xy);
            int room=Math.min(area.top-outer.top,outer.bottom-area.bottom);
            int extra=Math.max(0,Math.min(room,Math.round((56*dp-area.height())*.5f)));
            area.inset(0,-extra);
        }
        // Use the host's own side padding for the end arcs. Keep empty space
        // outside the original buttons out of gesture tracking.
        int pad=0;
        if (host==row && host.getPaddingLeft()>0 && host.getPaddingRight()>0) {
            Rect outer=bounds(host,xy);
            int room=Math.min(area.left-outer.left,outer.right-area.right);
            pad=Math.max(0,Math.min(Math.min(host.getPaddingLeft(),host.getPaddingRight()),
                    Math.min(room,Math.round(.2f*area.height()))));
            area.inset(-pad,0);
            for (int i=0;i<count;i++) centers[i]+=pad;
        }
        Target target=new Target(host,row,buttons,nodes,area,centers,NavRules.confirmed(mask,-1),tabRoles);
        target.sidePad=pad;
        target.colorSelection=colorSelection;
        target.musicRow=musicRow;
        return target;
    }
}

package dev.glassnav;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ImageView;
import java.util.IdentityHashMap;

/** Suppress recognized selection fills. Never remove an icon, parent or click listener. */
final class Indicators {
    private final IdentityHashMap<View, Drawable> saved = new IdentityHashMap<>();
    private final IdentityHashMap<View, Drawable> applied = new IdentityHashMap<>();
    private boolean material,iconRow;
    private View decorated;
    private Drawable selectedFill;
    private int lastChoice = -1;
    private Drawable lastBackground;
    private View[] captions;
    private int raise;

    static ViewGroup materialLabels(View button) {
        if (button instanceof ViewGroup cell && cell.getChildCount()<=10) {
            for (int j=0;j<cell.getChildCount();j++) {
                View v=cell.getChildAt(j);
                if (!(v instanceof ViewGroup group)) continue;
                String name=id(v);
                if (name.equals("navigation_bar_item_labels_group")) return group;
                if (name.equals("navigation_bar_item_content_container")) {
                    for (int k=0;k<Math.min(10,group.getChildCount());k++) {
                        View nested=group.getChildAt(k);
                        if (nested instanceof ViewGroup labels && id(nested).equals("navigation_bar_item_labels_group"))
                            return labels;
                    }
                }
            }
        }
        return null;
    }

    static boolean visibleLabel(ViewGroup group) {
        for (int i=0;i<group.getChildCount();i++)
            if (group.getChildAt(i) instanceof TextView v && v.getVisibility()==View.VISIBLE) return true;
        return false;
    }

    // Only move Material's decorative label groups. The slot, icon, badge
    // and click area stay put. Measure before attaching, change views on install.
    void planLabels(Detector.Target t,Fit.Artwork art,float dp) {
        int height=t.area.height();
        if (height>58*dp || art.icons==null || art.labels==null) return;
        int shift=(int)Math.min(4*dp,Math.min(6*dp-(height-art.labels.bottom),
                art.labels.top-art.icons.bottom-2*dp));
        if (shift<dp) return;
        View[] groups=new View[t.buttons.length];
        for (int i=0;i<groups.length;i++) {
            View v=materialLabels(t.buttons[i]);
            if (v==null || !v.isShown() || v.isClickable() || v.isFocusable() || v.getTranslationY()!=0) return;
            groups[i]=v;
        }
        captions=groups;
        raise=shift;
        Fit.Box b=art.labels;
        art.labels=new Fit.Box(b.left,b.top-shift,b.right,b.bottom-shift);
    }

    // Some Material bars draw the same flat panel once per button. Only
    // clear matching opaque fills. Keep ripples and per-item states intact.
    private static int commonFill(Detector.Target t) {
        int color=0;
        for (View slot:t.buttons) {
            if (!(slot.getBackground() instanceof ColorDrawable bg) || bg.isStateful()
                    || bg.getColor()>>>24!=255 || (color!=0 && color!=bg.getColor())
                    || materialLabels(slot)==null) return 0;
            color=bg.getColor();
        }
        return color;
    }

    void clearFill(Detector.Target t) {
        if (commonFill(t)!=0) for (View slot:t.buttons) replace(slot,null);
    }

    void install(Detector.Target t) {
        clearFill(t);
        if (captions!=null) for (View v:captions) v.setTranslationY(-raise);
        iconRow=isIconRow(t);
        for (View slot : t.buttons) {
            material(slot,0);
            View b=Detector.Target.control(slot);
            if (b.getBackground() instanceof RippleDrawable ripple) {
                // Bound only empty borderless ripples. Preserve masks, state
                // lists, touch feedback and any custom radius the app sets.
                if (ripple.getNumberOfLayers()==0 && ripple.getRadius()==RippleDrawable.RADIUS_AUTO
                        && ripple.getConstantState()!=null && b.getWidth()>0 && b.getHeight()>0) {
                    Drawable copy=ripple.getConstantState().newDrawable(b.getResources()).mutate();
                    if (copy instanceof RippleDrawable bounded) {
                        bounded.setRadius(Math.round(Math.min(b.getWidth(),b.getHeight())*.41f));
                        replace(b,bounded);
                    }
                }
            } else if (b.getBackground() instanceof StateListDrawable) {
                StateListDrawable original=(StateListDrawable)b.getBackground();
                StateListDrawable copy=withoutSelection(original,b.getResources());
                if (copy!=null) replace(b,copy);
            }
        }
        View bar = t.host;
        if (saved.isEmpty()) {
            try {
                if (Boolean.TRUE.equals(bar.getClass().getMethod("isItemActiveIndicatorEnabled").invoke(bar))) {
                    bar.getClass().getMethod("setItemActiveIndicatorEnabled", boolean.class).invoke(bar, false);
                    material = true;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
    }

    // A floating icon row may draw a custom solid selection directly on the
    // frame. Match the frame AND its separate glyph, never the avatar itself.
    boolean iconRow() { return iconRow; }

    private static boolean isIconRow(Detector.Target t) {
        if (t.buttons.length<3 || !id(t.host).equals("tab_bar")) return false;
        int icons=0;
        for (View slot:t.buttons) {
            if (!(slot instanceof ViewGroup) || !id(slot).endsWith("_tab")) return false;
            ViewGroup cell=(ViewGroup)slot;
            for (int i=0;i<Math.min(cell.getChildCount(),10);i++) {
                View child=cell.getChildAt(i);
                if (child instanceof ImageView && id(child).equals("tab_icon")) { icons++; break; }
            }
        }
        return icons>=t.buttons.length-1;
    }

    static String id(View view) {
        if (view.getId()==View.NO_ID) return "";
        try { return view.getResources().getResourceEntryName(view.getId()); }
        catch (Resources.NotFoundException ignored) { return ""; }
    }
    void select(Detector.Target t, int index) {
        if (index<0) return;
        View item=Detector.Target.control(t.buttons[index]);
        if (index==lastChoice && item.getBackground()==lastBackground) return;
        lastBackground=item.getBackground();
        lastChoice=index;
        if (decorated!=null) {
            if (decorated.getBackground()==null && (decorated.isSelected() || selectedFill.isStateful()))
                decorated.setBackground(selectedFill);
            decorated=null;
            selectedFill=null;
        }
        if (!item.isSelected() || item.getBackground()==null || !hasIcon(item,0)) return;
        if (!iconRow && !pill(item.getBackground())) return;
        if (!iconRow) for (View other:t.buttons) {
            View control=Detector.Target.control(other);
            if (!hasIcon(control,0) || (control!=item && pill(control.getBackground()))) return;
        }
        decorated=item;
        selectedFill=item.getBackground();
        item.setBackground(null);
        lastBackground=null;
    }

    private static boolean hasIcon(View v,int depth) {
        if (v instanceof ImageView) return ((ImageView)v).getDrawable()!=null;
        if (depth>=3 || !(v instanceof ViewGroup)) return false;
        ViewGroup group=(ViewGroup)v;
        for (int i=0;i<Math.min(8,group.getChildCount());i++)
            if (hasIcon(group.getChildAt(i),depth+1)) return true;
        return false;
    }

    private void replace(View view, Drawable d) {
        saved.put(view,view.getBackground());
        applied.put(view,d);
        view.setBackground(d);
    }

    private void material(View v, int depth) {
        if (depth > 4) return;
        if (v.getClass()==View.class && v.getId()!=View.NO_ID && v.getBackground()!=null) {
            try {
                if ("navigation_bar_item_active_indicator_view".equals(v.getResources().getResourceEntryName(v.getId())))
                    replace(v,null);
            } catch (Resources.NotFoundException ignored) {}
        } else if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            if (g.getChildCount()<=10) for(int i=0;i<g.getChildCount();i++) material(g.getChildAt(i),depth+1);
        }
    }

    private static boolean pill(Drawable d) {
        if (!(d instanceof GradientDrawable)) return false;
        GradientDrawable g=(GradientDrawable)d;
        return g.getShape()==GradientDrawable.RECTANGLE && g.getCornerRadius()>0 &&
                g.getColor()!=null && Color.alpha(g.getColor().getDefaultColor())>=100;
    }

    // Copy state specs instead of mutating a potentially shared app drawable. Keep
    // pressed, focused, disabled and non-selection states as the app defined them.
    private static StateListDrawable withoutSelection(StateListDrawable source, Resources res) {
        if (source.getClass()!=StateListDrawable.class || source.getStateCount()>12) return null;
        boolean changed=false;
        StateListDrawable result=new StateListDrawable();
        for (int i=0;i<source.getStateCount();i++) {
            int[] states=source.getStateSet(i);
            Drawable d=source.getStateDrawable(i);
            if (d==null || d.getConstantState()==null) return null;
            boolean selected=false, feedback=false;
            for (int state:states) {
                selected |= state==android.R.attr.state_selected || state==android.R.attr.state_checked
                        || state==android.R.attr.state_activated;
                feedback |= state==android.R.attr.state_pressed || state==android.R.attr.state_focused
                        || state==android.R.attr.state_hovered;
            }
            if (selected && !feedback && pill(d)) {
                result.addState(states,new ColorDrawable(Color.TRANSPARENT));
                changed=true;
            } else result.addState(states,d.getConstantState().newDrawable(res));
        }
        return changed ? result : null;
    }

    void restore(View bar) {
        if (captions!=null) for (View v:captions)
            if (v.getTranslationY()==-raise) v.setTranslationY(0);
        if (decorated!=null && decorated.getBackground()==null && (decorated.isSelected() || selectedFill.isStateful()))
            decorated.setBackground(selectedFill);
        saved.forEach((v,d) -> { if (v.getBackground()==applied.get(v)) v.setBackground(d); });
        saved.clear();
        applied.clear();
        if (material) {
            try { bar.getClass().getMethod("setItemActiveIndicatorEnabled",boolean.class).invoke(bar,true); }
            catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
    }

    private static boolean labelText(TextView label) {
        CharSequence text=label.getText();
        if (text==null || (label.getVisibility()==View.VISIBLE && Color.alpha(label.getCurrentTextColor())==0)) return false;
        for (int i=0;i<text.length();i++) {
            char c=text.charAt(i);
            if (!Character.isWhitespace(c) && !Character.isDigit(c) && c!='+' && c!='•' && c!='·') return true;
        }
        return false;
    }

    // Material keeps the inactive label laid out, scaled down and INVISIBLE.
    static boolean artwork(View v,int depth,Rect icons,Rect labels,android.graphics.Matrix matrix,float limit) {
        if (v.getVisibility()==View.GONE || v.getWidth()<=0 || v.getHeight()<=0) return false;
        boolean hidden=v.getVisibility()==View.INVISIBLE || v.getAlpha()<=.05f;
        if (hidden && !(v instanceof TextView)) return false;
        boolean wide=false;
        if (v instanceof ViewGroup group) {
            if (depth<6) for (int i=0;i<Math.min(group.getChildCount(),12);i++)
                wide|=artwork(group.getChildAt(i),depth+1,icons,labels,matrix,limit);
            return wide;
        }
        int w=v.getWidth(),h=v.getHeight();
        RectF r=new RectF();
        if (v instanceof TextView label) {
            int left=label.getCompoundPaddingLeft(), right=w-label.getCompoundPaddingRight();
            int top=label.getCompoundPaddingTop(), bottom=h-label.getCompoundPaddingBottom();
            android.text.Layout l=label.getLayout();
            if (l!=null && l.getLineCount()>0 && labelText(label)) {
                int x=left-label.getScrollX(), y=label.getTotalPaddingTop()-label.getScrollY();
                for (int i=0;i<l.getLineCount() && y+l.getLineTop(i)<bottom;i++) {
                    if (y+l.getLineBottom(i)<=top) continue;
                    float a=x+l.getLineLeft(i), b=x+l.getLineRight(i);
                    if (!Float.isFinite(a) || !Float.isFinite(b)) continue;
                    wide|=b-a>limit;
                    int t=Math.max(top,y+l.getLineTop(i)), end=Math.min(bottom,y+l.getLineBottom(i));
                    // The descent and extra font padding can reach the bottom of a short
                    // bar even when the actual letters have plenty of clearance.
                    CharSequence text=l.getText();
                    if (l.getLineCount()==1 && l.getEllipsisCount(i)==0 &&
                            !(text instanceof android.text.Spanned) && text.length()<=96) {
                        Rect ink=new Rect();
                        l.getPaint().getTextBounds(text,0,text.length(),ink);
                        int baseline=y+l.getLineBaseline(i);
                        if (!ink.isEmpty() && baseline+ink.bottom>t && baseline+ink.top<end) {
                            t=Math.max(t,baseline+ink.top-1);
                            end=Math.min(end,baseline+ink.bottom+1);
                        }
                    }
                    r.union(Math.max(left,a),t,Math.min(right,b),end);
                }
            }
            include(v,r,labels,matrix);
            if (hidden) return wide;
            r.setEmpty();
            // Absolute sides include resolved start/end drawables, even without text.
            Drawable[] side=label.getCompoundDrawables();
            for (int i=0;i<4;i++) if (side[i]!=null) {
                Rect d=side[i].getBounds();
                if (d.isEmpty() || side[i].getAlpha()==0) continue;
                int x=i==0 ? v.getPaddingLeft() : i==2 ? w-v.getPaddingRight()-d.width() : left+(right-left-d.width())/2;
                int y=i==1 ? v.getPaddingTop() : i==3 ? h-v.getPaddingBottom()-d.height() : top+(bottom-top-d.height())/2;
                r.union(x+d.left,y+d.top,x+d.right,y+d.bottom);
            }
        } else if (v instanceof ImageView image) {
            Drawable icon=image.getDrawable();
            if (icon==null || image.getImageAlpha()==0 || icon.getAlpha()==0) return false;
            int left=v.getPaddingLeft(),top=v.getPaddingTop(),right=w-v.getPaddingRight(),bottom=h-v.getPaddingBottom();
            if (right<=left || bottom<=top) return false;
            r.set(icon.getBounds());
            if (r.isEmpty()) r.set(left,top,right,bottom);
            else {
                image.getImageMatrix().mapRect(r);
                r.offset(left,top);
                if (image.getCropToPadding() && !r.intersect(left,top,right,bottom)) return false;
            }
        } else if (v instanceof Preview.Icon) r.set(0,0,w,h);
        else return false;
        include(v,r,icons,matrix);
        return wide;
    }

    private static void include(View v,RectF r,Rect out,android.graphics.Matrix matrix) {
        if (r.isEmpty() || !r.intersect(0,0,v.getWidth(),v.getHeight())) return;
        matrix.reset();
        float sx=v instanceof TextView ? v.getScaleX() : 1;
        float sy=v instanceof TextView ? v.getScaleY() : 1;
        if ((sx==0 || sy==0) && v.getParent() instanceof View parent) {
            // A collapsed label has no inverse. Rebuild its unscaled local transform.
            parent.transformMatrixToGlobal(matrix);
            matrix.preTranslate(v.getX()-parent.getScrollX(),v.getY()-parent.getScrollY());
            matrix.preRotate(v.getRotation(),v.getPivotX(),v.getPivotY());
            matrix.preScale(Math.max(1,sx),Math.max(1,sy),v.getPivotX(),v.getPivotY());
        } else {
            v.transformMatrixToGlobal(matrix);
            if (sx<1 || sy<1)
                matrix.preScale(sx>0 && sx<1 ? 1/sx : 1,sy>0 && sy<1 ? 1/sy : 1,v.getPivotX(),v.getPivotY());
        }
        matrix.mapRect(r);
        if (!Float.isFinite(r.width()) || !Float.isFinite(r.height())) return;
        out.union((int)Math.floor(r.left),(int)Math.floor(r.top),(int)Math.ceil(r.right),(int)Math.ceil(r.bottom));
    }

    // Respect a native selected label's own color. Repainting it in a
    // second offscreen layer can double its edges during the app's transition.
    static int nativeAccent(Detector.Target t) {
        if (t.virtual() || t.current<0) return 0;
        int selected=labelColor(t.buttons[t.current],0);
        if (Color.alpha(selected)<180) return 0;
        for (int i=0;i<t.buttons.length;i++) {
            if (i==t.current) continue;
            int c=labelColor(t.buttons[i],0);
            if (Color.alpha(c)<110 || Math.max(Math.abs(Color.red(c)-Color.red(selected)),
                    Math.max(Math.abs(Color.green(c)-Color.green(selected)),
                            Math.abs(Color.blue(c)-Color.blue(selected))))<24) return 0;
        }
        return selected;
    }

    // Only for a named bar or Spotify's four equal bottom slots. Some
    // custom bars express the active destination through text color alone.
    static int brightLabel(View[] slots) {
        int bright=0,low=255,high=0;
        for (int i=0;i<slots.length;i++) {
            int level=NavRules.labelLevel(labelColor(slots[i],0));
            if (level>=238) bright|=1<<i;
            else {
                low=Math.min(low,level);
                high=Math.max(high,level);
            }
        }
        return low>=120 && high<=212 && high-low<=16 && Integer.bitCount(bright)==1 ? bright : 0;
    }

    private static int labelColor(View child,int depth) {
        if (child.getVisibility()!=View.VISIBLE || child.getAlpha()<=0) return 0;
        int color=0;
        if (child instanceof TextView label && labelText(label)) color=label.getCurrentTextColor();
        else if (child instanceof ViewGroup group && depth<5) {
            for (int i=0;i<Math.min(group.getChildCount(),10);i++) {
                color=labelColor(group.getChildAt(i),depth+1);
                if (Color.alpha(color)>110) break;
            }
        }
        int alpha=Math.round(Color.alpha(color)*child.getAlpha());
        return (color&0xffffff) | (alpha<<24);
    }

    // Average color of an icon's opaque pixels, drawn once on a tiny software canvas.
    // Returns -1 for colorful or missing artwork.
    private static float iconLuminance(View v,int depth) {
        if (v.getVisibility()!=View.VISIBLE || v.getAlpha()<=0) return -1;
        if (v instanceof ImageView image) {
            Drawable icon=image.getDrawable();
            if (icon==null || icon instanceof android.graphics.drawable.Animatable
                    || image.getImageAlpha()==0 || icon.getAlpha()==0) return -1;
            Rect bounds=icon.getBounds();
            if (bounds.isEmpty()) return -1;
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(24,24,android.graphics.Bitmap.Config.ARGB_8888);
            int[] px=new int[24*24];
            try {
                // Never resize the app's live drawable to sample it.
                android.graphics.Canvas c=new android.graphics.Canvas(bitmap);
                c.scale(24f/bounds.width(),24f/bounds.height());
                c.translate(-bounds.left,-bounds.top);
                icon.draw(c);
                bitmap.getPixels(px,0,24,0,0,24,24);
            } catch (RuntimeException e) { return -1; }
            finally { bitmap.recycle(); }
            long r=0,g=0,b=0,n=0;
            for (int c:px) if ((c>>>24)>150) { r+=(c>>16)&255; g+=(c>>8)&255; b+=c&255; n++; }
            if (n<12) return -1;
            int cr=(int)(r/n),cg=(int)(g/n),cb=(int)(b/n);
            if (Math.max(cr,Math.max(cg,cb))-Math.min(cr,Math.min(cg,cb))>40) return -1;
            return Color.luminance(Color.rgb(cr,cg,cb));
        }
        if (v instanceof ViewGroup group && depth<4) {
            for (int i=0;i<Math.min(group.getChildCount(),8);i++) {
                float l=iconLuminance(group.getChildAt(i),depth+1);
                if (l>=0) return l;
            }
        }
        return -1;
    }

    static int opaqueFill(Drawable d) {
        if (d instanceof ColorDrawable) return ((ColorDrawable)d).getColor();
        if (d instanceof GradientDrawable) {
            ColorStateList colors=((GradientDrawable)d).getColor();
            return colors==null ? 0 : colors.getDefaultColor();
        }
        if (d!=null) try {
            ColorStateList list=(ColorStateList)d.getClass().getMethod("getFillColor").invoke(d);
            if (list!=null) return list.getDefaultColor();
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return 0;
    }

    // Glass must contrast with the app's own artwork. White labels or icons
    // need dark glass even when the bar itself is transparent or the app
    // chose dark mode separately from the system.
    static boolean dark(Detector.Target t, Drawable d) {
        int fill=opaqueFill(d);
        if (!t.virtual()) {
            int common=commonFill(t);
            if (common!=0) return Color.luminance(common)<.38f;
            for (int i=0;i<t.buttons.length;i++) {
                if (i==t.current) continue;
                int c=labelColor(t.buttons[i],0);
                if (Color.alpha(c)>110) {
                    float l=Color.luminance(c);
                    // Medium gray is common in both themes. Prefer the actual
                    // surface over guessing from a dim, unselected caption.
                    if (l>.10f && l<.50f) {
                        if (Color.alpha(fill)>200) return Color.luminance(fill)<.38f;
                        break;
                    }
                    return l>.39f;
                }
            }
            int light=0,dim=0;
            for (int i=0;i<t.buttons.length;i++) {
                if (i==t.current || id(t.buttons[i]).equals("profile_tab")) continue;
                float l=iconLuminance(t.buttons[i],0);
                if (l<0) continue;
                if (l>.5f) light++; else if (l<.2f) dim++;
            }
            if (light!=dim) return light>dim;
        }
        // Ignore nearly transparent fills. They don't decide what is behind the icons.
        if (Color.alpha(fill)>120) return Color.luminance(fill)<.38f;
        android.view.View root=t.host.getRootView();
        int window=opaqueFill(root==null ? null : root.getBackground());
        if (Color.alpha(window)>200) return Color.luminance(window)<.38f;
        try {
            android.content.res.TypedArray a=t.host.getContext().obtainStyledAttributes(new int[]{android.R.attr.isLightTheme});
            try { if (a.hasValue(0)) return !a.getBoolean(0,true); }
            finally { a.recycle(); }
        } catch (RuntimeException ignored) {}
        return t.host.getResources().getConfiguration().isNightModeActive();
    }
}

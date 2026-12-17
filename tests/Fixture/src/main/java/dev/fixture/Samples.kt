package dev.fixture

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.LinearLayoutManager
import android.view.WindowManager
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.Color as AC
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import com.google.android.material.bottomnavigation.BottomNavigationView

val names = listOf("Home","Library","Saved","Profile")
val socialTabs = listOf("Home","Explore","Create","Chat","Inbox")
val ids = listOf(android.R.drawable.ic_menu_view, android.R.drawable.ic_menu_agenda,
    android.R.drawable.btn_star_big_on,android.R.drawable.ic_menu_myplaces)
class Waves(c: Context):View(c) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var shift = 0
    var phase = 0f
    override fun onDraw(c: NativeCanvas) {
        c.drawColor(AC.rgb(226,234,248))
        val d = resources.displayMetrics.density
        paint.color = AC.rgb(61,144,241)
        c.drawCircle(width*.26f, height - 80*d,105*d,paint)
        paint.color = AC.rgb(223,91,91)
        c.drawCircle(width*.78f, height - 36*d,127*d,paint)
        paint.color = AC.rgb(40,60,85)
        paint.textSize=28*d
        c.drawText(names[shift],24*d,110*d,paint)
        for(i in 0..11) {
            paint.color=AC.argb(116,255,255,255)
            c.drawRect((i*44-32+shift*6-phase)*d,height-200*d,(i*44-20+shift*6-phase)*d,height.toFloat(),paint)
        }
    }
}
// One custom canvas, four accessible virtual controls and no child Views.
private class DrawnTabs(context: Context, private val kind: String, val pick: (Int)->Unit): View(context) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign=Paint.Align.CENTER
        textSize=15*resources.displayMetrics.density
    }
    private var selectedIndex=0
    private var pressedIndex=0
    private fun slot(x:Float)=(x*names.size/width).toInt().coerceIn(names.indices)
    private val helper=object: ExploreByTouchHelper(this) {
        override fun getVirtualViewAt(x:Float,y:Float)=slot(x)
        override fun getVisibleVirtualViews(ids:MutableList<Int>) { ids.addAll(names.indices) }
        override fun onPopulateNodeForVirtualView(i:Int,n:AccessibilityNodeInfoCompat) {
            n.className=when {
                kind=="canvasChoices" -> "android.widget.RadioButton"
                kind=="canvasAction" && i==3 -> "android.widget.Button"
                else -> "android.app.ActionBar\$Tab"
            }
            n.contentDescription=names[i]
            n.isClickable=true
            n.isSelected=i==selectedIndex
            n.addAction(AccessibilityNodeInfo.ACTION_CLICK)
            n.setBoundsInParent(android.graphics.Rect(width*i/names.size,0,width*(i+1)/names.size,height))
        }
        override fun onPerformActionForVirtualView(i:Int,action:Int,args:Bundle?):Boolean {
            if (i !in names.indices || action!=AccessibilityNodeInfo.ACTION_CLICK) return false
            pressedIndex=i
            return performClick()
        }
    }
    init {
        setBackgroundColor(AC.WHITE)
        isClickable=true
        ViewCompat.setAccessibilityDelegate(this,helper)
    }
    override fun onTouchEvent(e: MotionEvent):Boolean {
        if (e.actionMasked==MotionEvent.ACTION_DOWN) pressedIndex=slot(e.x)
        return super.onTouchEvent(e)
    }
    override fun performClick():Boolean {
        super.performClick()
        if (kind!="canvasAction" || pressedIndex!=3) selectedIndex=pressedIndex
        pick(pressedIndex)
        helper.invalidateRoot()
        invalidate()
        return true
    }
    override fun onDraw(c: NativeCanvas) {
        names.forEachIndexed { i,name->
            pen.color=if (i==selectedIndex) AC.rgb(0,58,149) else AC.rgb(20,26,32)
            c.drawText(if (kind=="canvasAction" && i==3) "Create" else name,width*(i+.5f)/names.size,height*.5f-(pen.ascent()+pen.descent())*.5f,pen)
        }
    }
}

// Like a Flutter view: the tabs exist only as pixels on a SurfaceView, while
// the parent publishes accessible virtual tabs for them.
private class SurfaceTabs(context: Context): FrameLayout(context) {
    private var selectedIndex=0
    private val surface=android.view.SurfaceView(context)
    private fun slot(x:Float)=(x*names.size/width).toInt().coerceIn(names.indices)
    private val helper=object: ExploreByTouchHelper(this) {
        override fun getVirtualViewAt(x:Float,y:Float)=slot(x)
        override fun getVisibleVirtualViews(ids:MutableList<Int>) { ids.addAll(names.indices) }
        override fun onPopulateNodeForVirtualView(i:Int,n:AccessibilityNodeInfoCompat) {
            n.className="android.app.ActionBar\$Tab"
            n.contentDescription=names[i]
            n.isClickable=true
            n.isSelected=i==selectedIndex
            n.addAction(AccessibilityNodeInfo.ACTION_CLICK)
            n.setBoundsInParent(android.graphics.Rect(width*i/names.size,0,width*(i+1)/names.size,height))
        }
        override fun onPerformActionForVirtualView(i:Int,action:Int,args:Bundle?)=false
    }
    init {
        ViewCompat.setAccessibilityDelegate(this,helper)
        surface.holder.addCallback(object: android.view.SurfaceHolder.Callback {
            override fun surfaceCreated(h: android.view.SurfaceHolder) {}
            override fun surfaceDestroyed(h: android.view.SurfaceHolder) {}
            override fun surfaceChanged(h: android.view.SurfaceHolder,f:Int,w:Int,ht:Int) {
                val c=h.lockCanvas() ?: return
                try {
                    c.drawColor(AC.rgb(18,20,28))
                    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign=Paint.Align.CENTER; textSize=16*resources.displayMetrics.density }
                    names.forEachIndexed { i,name ->
                        pen.color=if (i==selectedIndex) AC.rgb(120,180,255) else AC.WHITE
                        c.drawText(name,w*(i+.5f)/names.size,ht*.5f,pen)
                    }
                } finally { h.unlockCanvasAndPost(c) }
            }
        })
        addView(surface,LayoutParams(-1,-1))
    }
}

class Native: ComponentActivity() {
    private var replace: ((Int) -> Unit)?=null
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (replace!=null && event.actionMasked==MotionEvent.ACTION_DOWN) {
            window.decorView.postDelayed({replace?.invoke(2)},720)
        }
        return super.dispatchTouchEvent(event)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val kind = intent.getStringExtra("kind") ?: "material"
        if(kind=="secure") window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val frame = FrameLayout(this)
        val scene=Waves(this)
        val full = kind in listOf("overlay","clear","covered","alternate","layers","rolling","page","late")
        if (kind=="alternate") scene.shift=3
        val d = resources.displayMetrics.density
        if(kind=="separate") frame.addView(scene,FrameLayout.LayoutParams(-1,-1).apply{bottomMargin=(104*d).toInt()})
        else if (kind=="late") frame.postDelayed({ frame.addView(scene,0,FrameLayout.LayoutParams(-1,-1)) },2600)
        else frame.addView(scene)
        if (kind=="turn" || kind=="islands" || kind=="overlay") {
            // Replace the content during a hold, and again for each destination.
            replace={ i ->
                frame.removeViewAt(0)
                frame.addView(Waves(this).apply { shift=i },0,FrameLayout.LayoutParams(-1,-1))
            }
        }
        fun pick(i:Int) {
            if (replace!=null) replace?.invoke(i)
            else { scene.shift=i; scene.invalidate() }
        }
        if(full || kind=="mixed" || kind=="stacked" || kind=="dock" || kind=="islands") {
            // Some apps give the navigation its own full-size transparent window layer.
            val island = ComposeView(this)
            island.setContent {
                var pos by remember { mutableIntStateOf(0) }
                MaterialTheme {
                    val cover = if (kind=="covered" || kind=="alternate") Color(0xFFDCEDDE) else Color.Transparent
                    Box(if (full) Modifier.fillMaxSize().background(cover) else Modifier) {
                        if (kind=="page") {
                            Text("Foreground page",Modifier.padding(24.dp,64.dp))
                        }
                        NavigationBar(Modifier.align(Alignment.BottomCenter),
                            containerColor=if (kind=="clear") Color.Transparent else NavigationBarDefaults.containerColor) {
                            names.forEachIndexed { i, n ->
                                NavigationBarItem(selected=pos==i, onClick={pos=i; pick(i)},
                                    label={Text(n)}, icon={Text(listOf("◆","▤","★","●")[i])})
                            }
                        }
                    }
                }
            }
            frame.addView(island,FrameLayout.LayoutParams(-1,if (full) -1 else -2,Gravity.BOTTOM))
            if (kind=="rolling") {
                val animator=android.animation.ValueAnimator.ofFloat(0f,1200f)
                animator.startDelay=1150
                animator.duration=10000
                animator.interpolator=android.view.animation.LinearInterpolator()
                animator.addUpdateListener {
                    scene.phase=(it.animatedValue as Float)%44f
                    scene.invalidate()
                }
                animator.start()
            }
            if (kind=="dock") {
                // Scroll behaviors frequently translate the small Compose host as a unit.
                island.postDelayed({island.animate().translationY(30*d).setDuration(320).start()},1200)
                island.postDelayed({island.animate().translationY(112*d).setDuration(320).start()},2600)
                island.postDelayed({island.animate().translationY(0f).setDuration(380).start()},3900)
            }
            if(kind=="stacked" || kind=="layers") {
                // A separate transparent Compose host can have a large semantics tree
                // even though none of its content overlaps the bottom bar.
                repeat(if (kind=="layers") 2 else 1) { layer ->
                    val overlay=ComposeView(this)
                    overlay.setContent {
                        Column(Modifier.padding(top=(24+layer*280).dp)) {
                            repeat(10) { row ->
                                Row { repeat(6) { col ->
                                    Text(" ${row*6+col} ", Modifier.width(52.dp))
                                } }
                            }
                        }
                    }
                    frame.addView(overlay,FrameLayout.LayoutParams(-1,-1))
                    overlay.postDelayed({ overlay.visibility=View.GONE },2500)
                    overlay.postDelayed({ overlay.visibility=View.VISIBLE },4500)
                }
            }
        } else if (kind=="surfaceTabs") {
            frame.addView(SurfaceTabs(this),
                FrameLayout.LayoutParams(-1,(64*d).toInt(),Gravity.BOTTOM).apply{bottomMargin=(24*d).toInt()})
        } else if (kind in listOf("canvas","canvasChoices","canvasAction")) {
            frame.addView(DrawnTabs(this,kind,::pick),
                FrameLayout.LayoutParams(-1,(64*d).toInt(),Gravity.BOTTOM).apply{bottomMargin=(24*d).toInt()})
        } else if(kind=="recycled" || kind=="carousel") {
            val strip=RecyclerView(this)
            strip.layoutManager=LinearLayoutManager(this,RecyclerView.HORIZONTAL,false)
            strip.setBackgroundColor(AC.WHITE)
            val slot=resources.displayMetrics.widthPixels/4
            strip.adapter=object:RecyclerView.Adapter<RecyclerView.ViewHolder>(){
                override fun getItemCount()=if (kind=="carousel") 12 else 4
                override fun onCreateViewHolder(parent: ViewGroup,type: Int):RecyclerView.ViewHolder {
                    val t=TextView(parent.context)
                    t.gravity=Gravity.CENTER
                    t.setTextColor(AC.rgb(30,50,90))
                    t.layoutParams=RecyclerView.LayoutParams(slot,-1)
                    return object: RecyclerView.ViewHolder(t){}
                }
                override fun onBindViewHolder(holder: RecyclerView.ViewHolder,i: Int) {
                    val item=holder.itemView as TextView
                    item.text=names[i%4]
                    item.isSelected=i==scene.shift
                    item.setOnClickListener {
                        pick(i%4)
                        for(j in 0 until strip.childCount) strip.getChildAt(j).isSelected=strip.getChildAt(j)==item
                    }
                }
            }
            frame.addView(strip,FrameLayout.LayoutParams(-1,(68*d).toInt(),Gravity.BOTTOM).apply{bottomMargin=(24*d).toInt()})
        } else if(kind in listOf("custom","actions","top","slide","cover","reveal","reference","turn","roles","choices")) {
            val bar=LinearLayout(this)
            bar.setBackgroundColor(AC.WHITE)
            repeat(4){i->
                val t = TextView(this)
                t.text=names[i]
                t.gravity=Gravity.CENTER
                t.setTextColor(AC.rgb(30,50,90))
                if (kind=="roles" || kind=="choices") {
                    // Cross-platform views can expose selection only through Android's node.
                    t.accessibilityDelegate=object:View.AccessibilityDelegate() {
                        override fun onInitializeAccessibilityNodeInfo(host:View, info:AccessibilityNodeInfo) {
                            super.onInitializeAccessibilityNodeInfo(host,info)
                            info.className=if(kind=="roles") "android.app.ActionBar\$Tab" else "android.widget.RadioButton"
                            info.isSelected=scene.shift==i
                        }
                    }
                    t.setOnClickListener {pick(i)}
                } else {
                    t.isSelected=i==0 && kind!="actions"
                    t.setOnClickListener { pick(i); for(j in 0..3) bar.getChildAt(j).isSelected=j==i }
                }
                bar.addView(t,LinearLayout.LayoutParams(0,-1,1f))
            }
            frame.addView(bar,FrameLayout.LayoutParams(-1,(68*d).toInt(),if(kind=="top") Gravity.TOP else Gravity.BOTTOM).apply{bottomMargin=(24*d).toInt();topMargin=(35*d).toInt()})
            if (kind=="slide") {
                bar.translationY=-28*d
                bar.postDelayed({ bar.animate().translationY(0f).setDuration(360).start() },1600)
            }
            if (kind=="cover") {
                // Many page switches leave the original feed attached below its successor.
                bar.postDelayed({
                    frame.addView(Waves(this).apply { shift=2 },1,FrameLayout.LayoutParams(-1,-1))
                },1600)
            }
            if (kind=="reveal") {
                // Retained pages can change visibility without changing the child count.
                val page=Waves(this).apply { shift=2; visibility=View.INVISIBLE }
                frame.addView(page,1,FrameLayout.LayoutParams(-1,-1))
                bar.postDelayed({page.visibility=View.VISIBLE},1600)
            }
            if (kind=="reference") scene.shift=2
        } else if (kind=="music") {
            // A padded native row over a neutral ramp for measuring tint and rim coverage.
            scene.visibility=View.GONE
            frame.addView(View(this).apply {
                background=android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0xffbebfc0.toInt(),0xff81868b.toInt(),0xff666c70.toInt()))
            })
            val bar=BottomTabBar(this)
            val pad=Math.round(13*d)
            bar.setPadding(pad,0,pad,0)
            bar.setBackgroundColor(AC.WHITE)
            val colors=android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
                intArrayOf(AC.rgb(200,20,66),AC.rgb(8,7,11)))
            listOf("Home","New","Radio","Library").forEachIndexed { i,name ->
                val cell=LinearLayout(this)
                cell.orientation=LinearLayout.VERTICAL
                cell.gravity=Gravity.CENTER
                val size=Math.round(22*d)
                val icon=android.widget.ImageView(this)
                icon.setImageBitmap(musicIcon(i,size))
                icon.imageTintList=colors
                cell.addView(icon,LinearLayout.LayoutParams(size,size))
                val text=TextView(this)
                text.text=name
                text.textSize=10.5f
                text.includeFontPadding=false
                text.setTextColor(colors)
                cell.addView(text,LinearLayout.LayoutParams(-2,-2).apply { topMargin=Math.round(5*d) })
                cell.isSelected=i==0
                cell.setOnClickListener { for (j in 0..3) bar.getChildAt(j).isSelected=j==i }
                bar.addView(cell,LinearLayout.LayoutParams(0,-1,1f))
            }
            frame.addView(bar,FrameLayout.LayoutParams(Math.round(294*d),Math.round(70*d),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin=Math.round(38*d) })
        } else if (kind=="lowTabs") {
            // Each tab spans the full bar height but draws its icon low,
            // above an empty strip, like a label-free video app bar.
            val bar=BottomTabBar(this)
            bar.setBackgroundColor(AC.BLACK)
            scene.visibility=View.GONE
            frame.setBackgroundColor(AC.rgb(110,70,40))
            repeat(4) { i ->
                val tab=FrameLayout(this)
                tab.isClickable=true
                tab.isSelected=i==1
                val icon=android.widget.ImageView(this)
                icon.setImageResource(ids[i])
                icon.setColorFilter(AC.WHITE)
                tab.addView(icon,FrameLayout.LayoutParams((26*d).toInt(),(26*d).toInt(),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=(7*d).toInt()})
                tab.setOnClickListener { pick(i); for (j in 0..3) bar.getChildAt(j).isSelected=j==i }
                bar.addView(tab,LinearLayout.LayoutParams(0,-1,1f))
            }
            frame.addView(bar,FrameLayout.LayoutParams(-1,(58*d).toInt(),Gravity.BOTTOM).apply{bottomMargin=(24*d).toInt()})
        } else if (kind=="tile" || kind=="grayDark" || kind=="compactShift") {
            val bar=BottomNavigationView(this)
            val shift=kind=="compactShift"
            val titles=if (shift) listOf("Home","Subscriptions","Library")
                else listOf("Speed","Video","Outages","Map")
            val bg=AC.rgb(17,18,31)
            frame.setBackgroundColor(bg)
            if (kind=="grayDark") scene.visibility=View.GONE
            titles.forEachIndexed { i, text -> bar.menu.add(0,i+1,i,text).setIcon(ids[i%4]) }
            val tint=android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),
                intArrayOf(if(kind=="grayDark") AC.rgb(255,145,0) else AC.WHITE,AC.rgb(158,158,158)))
            bar.itemIconTintList=tint
            bar.itemTextColor=tint
            bar.setBackgroundColor(bg)
            bar.isItemHorizontalTranslationEnabled=false
            bar.labelVisibilityMode=if(shift) com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_SELECTED
                else com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED
            val h=Math.round((if(shift) 64 else 56)*d)
            val gap=Math.round(15*d)
            if(kind!="grayDark") (scene.layoutParams as FrameLayout.LayoutParams).bottomMargin=h+gap
            ViewCompat.setOnApplyWindowInsetsListener(bar) { _,insets -> insets }
            bar.setOnItemSelectedListener { pick(it.itemId-1); true }
            frame.addView(bar,FrameLayout.LayoutParams(-1,h,Gravity.BOTTOM).apply { bottomMargin=gap })
            if(kind=="tile") {
                val row=bar.getChildAt(0) as ViewGroup
                repeat(row.childCount) { row.getChildAt(it).setBackgroundColor(bg) }
            }
        } else if (kind=="lms" || kind=="lmsShort" || kind=="lmsLarge" || kind=="lowIcons") {
            // A five-tab labeled bar with long end labels and counters, and an
            // icon-only bar that reserves a strip above its icons.
            val bar=BottomNavigationView(this)
            val compact=kind=="lmsShort" || kind=="lmsLarge"
            val lms=kind=="lms" || compact
            val titles=listOf("Dashboard","Calendar","To-do","Notifications","Inbox")
            repeat(if (lms) 5 else 4) { i ->
                val item=bar.menu.add(0,i+1,i,titles[i])
                if (compact) item.setIcon(courseIcon(i,bar.itemIconSize))
                else item.setIcon(ids[i%4])
            }
            frame.setBackgroundColor(AC.rgb(24,26,29))
            scene.visibility=View.GONE
            val list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
            repeat(14) { i ->
                list.addView(TextView(this).apply {
                    text="Course ${i+1}"; setTextColor(AC.WHITE); textSize=20f
                    setPadding((24*d).toInt(),(40*d).toInt(),0,(40*d).toInt())
                    setBackgroundColor(listOf(AC.rgb(70,140,70),AC.rgb(150,120,160),AC.rgb(190,110,40),AC.rgb(40,60,120))[i%4])
                },LinearLayout.LayoutParams(-1,-2).apply { setMargins((16*d).toInt(),(8*d).toInt(),(16*d).toInt(),0) })
            }
            val feed=ScrollView(this).apply { addView(list) }
            frame.addView(feed,0)
            bar.setBackgroundColor(if (lms) AC.rgb(30,33,36) else AC.BLACK)
            val states=arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf())
            val tint=android.content.res.ColorStateList(states,
                intArrayOf(if (compact) AC.rgb(0,129,0) else if (lms) AC.rgb(40,170,60) else AC.WHITE, if (lms) AC.WHITE else AC.rgb(200,200,200)))
            bar.itemIconTintList=tint
            bar.itemTextColor=tint
            bar.labelVisibilityMode=if (lms) com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED
                else com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_UNLABELED
            val params=FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM)
            if (compact) {
                // A reserved 50 dp strip with a colorful feed ending against its top edge.
                params.height=Math.round(50*d)
                params.bottomMargin=Math.round(22*d)
                (feed.layoutParams as FrameLayout.LayoutParams).bottomMargin=params.height+params.bottomMargin
                ViewCompat.setOnApplyWindowInsetsListener(bar) { _,insets -> insets }
                bar.itemPaddingTop=Math.round(9*d)
                bar.itemPaddingBottom=Math.round(3*d)
                bar.isItemActiveIndicatorEnabled=false
                if (kind=="lmsShort") {
                    // Keep a larger type variant to exercise an overfull tab.
                    fun style(view:View) {
                        if (view is TextView) {
                            view.textSize=10f
                            view.letterSpacing=0f
                        }
                        if (view is ViewGroup) repeat(view.childCount) { style(view.getChildAt(it)) }
                    }
                    style(bar)
                }
                for (id in 3..4) bar.getOrCreateBadge(id).apply {
                    number=if (id==3) 53 else 31
                    backgroundColor=AC.rgb(95,158,227)
                    badgeTextColor=AC.rgb(8,23,40)
                }
            }
            else if (lms) { bar.getOrCreateBadge(3).number=55; bar.getOrCreateBadge(4).number=34 }
            else bar.setPadding(0,(18*d).toInt(),0,0)
            bar.setOnItemSelectedListener { pick(it.itemId-1); true }
            frame.addView(bar,params)
        } else {
            val bar=BottomNavigationView(this)
            repeat(4){ i-> bar.menu.add(0,i+1,i,names[i]).setIcon(ids[i]) }
            bar.setOnItemSelectedListener { pick(it.itemId-1); true }
            frame.addView(bar,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM))
        }
        setContentView(frame)
    }
}
// Both pages draw content and tabs into one Compose host. The last visible
// headline crosses the top of the inbox bar at launch, even on taller screens.
@Composable
private fun DarkFeed(inbox:Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xff0d1013))) {
        val colors=listOf(Color(0xff21815a),Color(0xff367dc3),Color(0xff9c4673),Color(0xff614135))
        val start=maxHeight - if (inbox) 96.dp*7+78.dp else 164.dp*3+204.dp
        Text(if (inbox) "Activity" else "Recents",Modifier.padding(16.dp,46.dp),
            color=Color.White,style=MaterialTheme.typography.headlineMedium)
        LazyColumn(Modifier.fillMaxSize().padding(top=start.coerceAtLeast(0.dp))) {
            items(32) { i ->
                if (inbox) Row(Modifier.fillMaxWidth().height(96.dp).padding(horizontal=16.dp)) {
                    Box(Modifier.size(32.dp).background(colors[i%4],CircleShape),contentAlignment=Alignment.Center) {
                        Text("◆",color=Color(0xffe4c4a1))
                    }
                    Column(Modifier.padding(start=12.dp)) {
                        Text("A reader replied to your comment",style=MaterialTheme.typography.titleSmall,
                            color=Color(0xff9bb1bd),maxLines=1)
                        Text("The new photos from the trail look great. Thanks for sharing!",
                            color=Color(0xffbdc7ce),style=MaterialTheme.typography.bodyMedium)
                        Text("${i+1} h",color=Color.Gray,style=MaterialTheme.typography.labelMedium)
                    }
                } else Row(Modifier.fillMaxWidth().height(164.dp).padding(horizontal=8.dp)) {
                    repeat(2) { j ->
                        Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                            Box(Modifier.fillMaxWidth().height(144.dp).background(colors[(i+j)%4],RoundedCornerShape(6.dp)),
                                contentAlignment=Alignment.Center) {
                                Text("Mix ${2*i+j+1}",color=Color.White,style=MaterialTheme.typography.headlineLarge)
                            }
                            Text("Daily picks",color=Color.LightGray)
                        }
                    }
                }
            }
        }
    }
}

class Declarative: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val kind = intent.getStringExtra("kind")
        val inbox=kind=="inbox"
        val shade=kind=="shade"
        setContent {
            var pos by remember { mutableIntStateOf(if (inbox) 2 else 0) }
            var visible by remember { mutableStateOf(true) }
            var generation by remember { mutableIntStateOf(0) }
            var shift by remember { mutableIntStateOf(0) }
            if (kind=="glide" || kind=="rebuild") LaunchedEffect(Unit) {
                delay(1200)
                for (n in 1..16) { shift=n*2; delay(20) }
                delay(950)
                for (n in 1..20) { shift=32+n*4; delay(16) }
                delay(900)
                if (kind=="rebuild") {
                    // A new destination can replace the offscreen row with fresh IDs
                    // and go idle before the previous host has expired.
                    generation++
                    shift=0
                } else for (n in 1..28) { shift=112-n*4; delay(16) }
                pos=3
            }
            if (kind == "welcome") LaunchedEffect(Unit) {
                delay(230)
                visible = false
            }
            if (kind == "transient") LaunchedEffect(Unit) {
                delay(1250)
                pos = -1
                delay(130)
                pos = 2
                generation++
                delay(1150)
                visible = false
                delay(1050)
                visible = true
                generation++
                pos = 1
                delay(650)
                pos = 3
            }
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFFEEF2F6))) {
                    val titles=if (kind=="social") socialTabs else names
                    Text(titles.getOrNull(pos) ?: "Changing", Modifier.padding(32.dp,92.dp), style=MaterialTheme.typography.headlineLarge)
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0xFF41BBFE),168.dp.toPx(),Offset(size.width*.3f,size.height-108.dp.toPx()))
                        drawCircle(Color(0xFFEF915A),113.dp.toPx(),Offset(size.width*.8f,size.height-136.dp.toPx()))
                    }
                    if (kind=="stream") {
                        val feed=rememberLazyListState()
                        val density=resources.displayMetrics.density
                        LaunchedEffect(feed) {
                            delay(1200)
                            feed.animateScrollBy(7200f*density,tween(10000,easing=LinearEasing))
                        }
                        LazyColumn(Modifier.fillMaxSize().background(Color(0xFFF4F3F0)),state=feed) {
                            items(100) { i ->
                                Column(Modifier.padding(12.dp)) {
                                    Text("Field notes   /   ${i+1}")
                                    Spacer(Modifier.fillMaxWidth().height(186.dp).background(
                                        if (i%2==0) Color(0xFF4BBDD3) else Color(0xFFDF835E)))
                                }
                            }
                        }
                    }
                    if (!visible && kind == "welcome") {
                        Button({}, Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .navigationBarsPadding().padding(16.dp)) { Text("Next") }
                    }
                    if (inbox || shade) DarkFeed(inbox)
                    if (kind=="player" || kind=="playerOnly" || shade) {
                        // A separate transport row above three destinations and one action.
                        val panel=Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        Column(if (shade) panel.background(Brush.verticalGradient(
                            listOf(Color.Transparent,Color(0xd0000000),Color(0xfa000000)))).padding(bottom=15.dp)
                            else panel.background(Color(0xFF111111)).navigationBarsPadding()) {
                            val track=Modifier.fillMaxWidth().height(56.dp)
                            Row(if (shade) track.padding(horizontal=8.dp).background(Color(0xff440c25),RoundedCornerShape(6.dp))
                                else track.background(Color(0xFF292929)),
                                verticalAlignment=Alignment.CenterVertically) {
                                Text("  Evening lights",Modifier.weight(1f),color=Color.White)
                                for (icon in listOf("▤","✓","▶")) Box(Modifier.size(48.dp)
                                    .clickable(role=Role.Button) { generation+=10 },contentAlignment=Alignment.Center) {
                                    Text(icon,color=Color.White)
                                }
                            }
                            if (shade) Spacer(Modifier.height(9.dp))
                            if (kind!="playerOnly") Row(Modifier.fillMaxWidth().height(if (shade) 47.dp else 58.dp)) {
                                listOf("Home","Search","Your Library","Create").forEachIndexed { i, label ->
                                    val cell=Modifier.weight(1f).fillMaxHeight()
                                    val control=if (i==3) cell.clickable(role=Role.Button) { generation++ }
                                        else cell.selectable(pos==i,role=Role.Tab) { pos=i }
                                    val tint=if (pos==i) Color.White else Color.LightGray
                                    Column(control,horizontalAlignment=Alignment.CenterHorizontally,
                                        verticalArrangement=Arrangement.Center) {
                                        Text(listOf("◆","○","▤","+")[i],color=tint,style=MaterialTheme.typography.titleLarge)
                                        Text(label,color=tint,style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                            } else Spacer(Modifier.height(58.dp))
                        }
                        if (!shade) Text("Chosen $pos • Actions $generation", Modifier.padding(32.dp,164.dp))
                    } else if (kind=="caption" || inbox) {
                        // A dark compact bar with small labels near the bottom edge.
                        val panel=Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        Row((if (inbox) panel.background(Color(0xff0d1013)).padding(bottom=15.dp)
                            else panel.background(Color(0xFF181A1E)).navigationBarsPadding()).height(50.dp)) {
                            listOf("Home","Create","Inbox","You").forEachIndexed { i, label ->
                                val cell=Modifier.weight(1f).fillMaxHeight()
                                val control=if (i==1) cell.clickable(role=Role.Button) { generation++ }
                                    else cell.selectable(pos==i,role=Role.Tab) { pos=i }
                                Column(control,horizontalAlignment=Alignment.CenterHorizontally,
                                    verticalArrangement=Arrangement.SpaceBetween) {
                                    val tint=if (inbox && i!=pos) Color(0xff91a7b5) else Color.White
                                    Text(listOf("◆","+","△","●")[i],color=tint,style=MaterialTheme.typography.titleLarge)
                                    Text(label,color=tint,style=MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    } else if (kind=="social") {
                        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xFF181A1E))
                            .navigationBarsPadding().height(56.dp)) {
                            socialTabs.forEachIndexed { i, label ->
                                val cell=Modifier.weight(1f).fillMaxHeight()
                                val control=if (i==2) cell.clickable(role=Role.Button) { generation++ }
                                    else cell.selectable(pos==i,role=Role.Tab) { pos=i }
                                Box(control,contentAlignment=Alignment.Center) {
                                    Text(label, color=if (i==pos) Color.White else Color.LightGray)
                                }
                            }
                        }
                        Text("Chosen $pos • Actions $generation", Modifier.padding(32.dp,164.dp))
                    } else if (kind=="indicator") {
                        NavigationBar(Modifier.align(Alignment.BottomCenter)) {
                            names.forEachIndexed { i,n ->
                                NavigationBarItem(selected=pos==i, onClick={pos=i}, label={Text(n)},
                                    colors=NavigationBarItemDefaults.colors(
                                        selectedIconColor=Color.White,indicatorColor=Color(0xFF184078)),
                                    icon={
                                        BadgedBox(badge={ if(i==0) Badge(containerColor=Color.Red) }) {
                                            Text(listOf("◆","▤","★","●")[i])
                                        }
                                    })
                            }
                        }
                    } else if (visible) key(generation) { NavigationBar(Modifier.align(Alignment.BottomCenter).offset(y=shift.dp)) {
                        (if (kind=="pair") names.take(2) else names).forEachIndexed { i, n ->
                            NavigationBarItem(selected=pos==i, onClick={pos=i}, label={Text(n)},
                                icon={Text(listOf("◆","▤","★","●")[i])})
                        }
                    } }
                }
            }
        }
    }
}

class BottomTabBar(context: Context): LinearLayout(context)

// Rasterize once at the Material icon size. The bar supplies both tint and checked state.
private fun Native.courseIcon(i:Int,size:Int): android.graphics.drawable.StateListDrawable {
    fun draw(checked:Boolean): android.graphics.drawable.BitmapDrawable {
        val image=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888)
        val c=NativeCanvas(image)
        c.scale(size/24f,size/24f)
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style=if (checked) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
            strokeWidth=1.85f
            strokeCap=Paint.Cap.ROUND
            strokeJoin=Paint.Join.ROUND
        }
        fun line(path:String) = c.drawPath(androidx.core.graphics.PathParser.createPathFromPathData(path),p)
        fun detail() {
            p.style=Paint.Style.STROKE
            if (checked) p.xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        when (i) {
            0 -> for (x in listOf(3f,14f)) for (y in listOf(3f,14f))
                c.drawRoundRect(x,y,x+7f,y+7f,1.8f,1.8f,p)
            1 -> {
                c.drawRoundRect(3f,4.5f,21f,21f,3f,3f,p)
                line("M7.5 2.3V6 M16.5 2.3V6")
                detail()
                c.drawLine(3f,9f,21f,9f,p)
                for (x in listOf(7.6f,12f,16.4f)) for (y in listOf(13f,17f)) c.drawPoint(x,y,p)
            }
            2 -> {
                c.drawCircle(10.5f,12.4f,8.9f,p)
                detail()
                line("M5.5 12.6L8.3 15.4L12.5 11.2")
            }
            3 -> {
                line("M10.5 3.5C6.5 3.5 4 6.3 4 10V12Q4 14 2.2 16Q1 18 3.4 18H17.6Q20 18 18.8 16Q17 14 17 12V10C17 6.3 14.5 3.5 10.5 3.5Z")
                p.style=Paint.Style.STROKE
                line("M10.5 2V3.5 M8.5 20.8Q10.5 22.6 12.5 20.8")
            }
            4 -> {
                c.drawRoundRect(2f,4.5f,22f,19.5f,3f,3f,p)
                detail()
                line("M2.5 7L10.5 12.6Q12 13.7 13.5 12.6L21.5 7")
            }
        }
        // Keep a sliver of negative space beside the two-digit counters.
        if (i==2 || i==3) {
            p.style=Paint.Style.FILL
            p.xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            c.drawRoundRect(11f,-3.5f,34f,14.8f,9f,9f,p)
        }
        return android.graphics.drawable.BitmapDrawable(resources,image)
    }
    return android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked),draw(true))
        addState(intArrayOf(),draw(false))
    }
}

private fun musicIcon(i:Int,size:Int):android.graphics.Bitmap {
    val image=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888)
    val c=NativeCanvas(image)
    c.scale(size/24f,size/24f)
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    when (i) {
        0 -> {
            p.pathEffect=android.graphics.CornerPathEffect(1.5f)
            c.drawPath(androidx.core.graphics.PathParser.createPathFromPathData(
                "M0 10L12 0L24 10V24H15V15H9V24H0Z"),p)
        }
        1 -> for (x in listOf(2f,13f)) for (y in listOf(2f,13f))
            c.drawRoundRect(x,y,x+9,y+9,1.6f,1.6f,p)
        2 -> {
            c.drawCircle(12f,12f,2f,p)
            p.style=Paint.Style.STROKE
            p.strokeWidth=1.6f
            p.strokeCap=Paint.Cap.ROUND
            for (r in listOf(5f,8f,11f)) for (a in listOf(-42f,138f))
                c.drawArc(12-r,12-r,12+r,12+r,a,84f,false,p)
        }
        else -> {
            c.drawRoundRect(5f,0f,19f,1.5f,1f,1f,p)
            c.drawRoundRect(3f,3f,21f,4.5f,1f,1f,p)
            c.drawRoundRect(2f,6f,22f,24f,3f,3f,p)
            p.xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            c.drawPath(androidx.core.graphics.PathParser.createPathFromPathData(
                "M10 10L17 8.5V18H15.5V12L11.5 13V19H10Z"),p)
            c.drawOval(7f,17f,11.5f,20.5f,p)
            c.drawOval(12.5f,16f,17f,19.5f,p)
        }
    }
    return image
}

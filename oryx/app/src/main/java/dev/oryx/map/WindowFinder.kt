package dev.oryx.map

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Region
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.SparseArray
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo as Win

internal data class Target(val id:Int, val display:Int, val box:Rect)

/** Resolve the *game's* display. The launcher can be on a different screen.
 * No text, screenshots, page titles or browser URLs are read. */
internal class WindowFinder(private val service:AccessibilityService) {
    private val screens=service.getSystemService(DisplayManager::class.java)!!
    private val power=service.getSystemService(PowerManager::class.java)!!
    private val guard=service.getSystemService(KeyguardManager::class.java)!!
    private var lastWindow=-1
    private var lastDisplay=-1
    private var lastAt=0L
    private var probeAfter=0L

    fun reset(){
        lastWindow=-1
        lastDisplay=-1
        lastAt=0L
        probeAfter=0L
    }
    fun observe(e:AccessibilityEvent,pkg:String){
        if(e.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.windowId<0)return
        if(e.packageName?.toString()==pkg){
            lastWindow=e.windowId
            lastDisplay=e.displayId
            lastAt=SystemClock.uptimeMillis()
            probeAfter=0L
        }else if(e.windowId==lastWindow)reset()
    }
    @Suppress("DEPRECATION")
    private fun clipped(id:Int,screen:Int,b:Rect):Target? {
        val display=screens.getDisplay(screen)?:return null
        if(!display.isValid || display.state==Display.STATE_OFF)return null
        if(!power.isInteractive && screen==Display.DEFAULT_DISPLAY)return null
        val size=Point()
        display.getRealSize(size)
        val r=WindowPolicy.visible(b.left,b.top,b.right,b.bottom,size.x,size.y)?:return null
        return Target(id,screen,Rect(r[0],r[1],r[2],r[3]))
    }
    private fun keyboard(list:List<Win>,screen:Int):Boolean {
        val imes=list.filter{it.type==Win.TYPE_INPUT_METHOD}
        if(imes.isEmpty())return false
        val display=screens.getDisplay(screen)?:return true
        val dpi=service.createDisplayContext(display).resources.displayMetrics.densityDpi
        return imes.any{w->
            val area=Region()
            w.getRegionInScreen(area)
            val b=area.bounds
            WindowPolicy.blocksInput(w.isFocused,b.width(),b.height(),dpi)
        }
    }
    private fun matches(w:Win,screen:Int,pkg:String,current:Target?):Boolean {
        if(w.id<0)return false
        if(current!=null && w.id==current.id && screen==current.display)return true
        val node=runCatching { w.getRoot(0) }.getOrNull()
            ?:runCatching{service.rootInActiveWindow?.takeIf{it.windowId==w.id}}.getOrNull()
        val owner=node?.packageName?.toString()
        if(!owner.isNullOrBlank())return owner==pkg
        return lastWindow==w.id && (lastDisplay<0 || lastDisplay==screen) &&
            SystemClock.uptimeMillis()-lastAt<3000
    }

    fun find(pkg:String,uid:Int,launch:Int,lab:Boolean,current:Target?,capturing:Boolean,bridge:ITouch):Target? {
        if(guard.isDeviceLocked || lab && !BoardActivity.live)return null
        val sets=runCatching{service.windowsOnAllDisplays}.getOrNull()?:SparseArray<List<Win>>()
        var best:Target?=null
        var score=-1
        val blocked=mutableSetOf<Int>()
        for(i in 0 until sets.size()){
            val screen=sets.keyAt(i)
            val list=sets.valueAt(i)?:continue
            if(keyboard(list,screen)){blocked.add(screen);continue}
            val focused=list.firstOrNull{it.isFocused && it.type!=Win.TYPE_ACCESSIBILITY_OVERLAY}
            val ours=capturing && current?.display==screen
            val top=list.firstOrNull{it.type==Win.TYPE_APPLICATION}
            if(focused!=null && focused.type!=Win.TYPE_APPLICATION){blocked.add(screen);continue}
            if(ours && current!=null && current.id>=0 && top!=null && top.id!=current.id){
                blocked.add(screen);continue
            }
            for(w in list){
                if(w.type!=Win.TYPE_APPLICATION)continue
                val same=current!=null && current.display==screen && current.id==w.id
                val rank=WindowPolicy.priority(w.isFocused || (ours && same),w.isActive,
                    focused!=null && focused.id!=w.id,same,screen==launch)
                if(rank<=score)continue
                if(!matches(w,screen,pkg,current)){
                    // If a different application is known to have input focus,
                    // never treat a hidden game as the active window.
                    if(w.isFocused && runCatching{w.getRoot(0)?.packageName}.getOrNull()?.let{it.toString()!=pkg}==true)
                        blocked.add(screen)
                    continue
                }
                val bounds=Rect()
                w.getBoundsInScreen(bounds)
                val hit=clipped(w.id,screen,bounds)?:continue
                best=hit
                score=rank
            }
        }
        if(best!=null)return best
        // Last resort for DeX/desktop builds that omit a display, hide the
        // root or don't flag either window as active. No unverified full-screen
        // coordinates. A missing or denied task query leaves controls paused.
        val now=SystemClock.uptimeMillis()
        if(current==null && now<probeAfter)return null
        probeAfter=now+350
        val a=runCatching{bridge.focusedBounds(pkg,uid)}.getOrNull()?:return null
        if(a.size!=6 || a[0] in blocked || a[1]<0)return null
        val result=clipped(-2-a[1],a[0],Rect(a[2],a[3],a[4],a[5]))?:return null
        probeAfter=0L
        return if(current!=null && current.id>=0 && result.display==current.display &&
            result.box==current.box)current else result
    }
}

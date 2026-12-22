package dev.oryx.map

import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import kotlin.system.exitProcess

const val GAME = "com.supercell.brawlstars"
const val SELF = "dev.oryx.map.v21"

/**
 * Shizuku UserService, loaded only on explicit request. The app has no shell
 * command interface. A session can address only a known package's UID. There
 * is deliberately no fallback to untargeted or accessibility injection.
 */
class TouchBridge : ITouch.Stub() {
    private var owner = -1
    private var target = -1
    private var routed=false
    private var display = -1
    private var l=0
    private var t=0
    private var r=0
    private var b=0
    private var count=0
    private var down=0L
    private var stamp=0L
    private var token: IBinder?=null
    private var death: IBinder.DeathRecipient?=null
    private val props=Array(ControlMap.LIMIT) { MotionEvent.PointerProperties().apply { toolType=MotionEvent.TOOL_TYPE_FINGER } }
    private val coords=Array(ControlMap.LIMIT) { MotionEvent.PointerCoords().apply { size=.06f } }
    private val inputClass by lazy { Class.forName("android.hardware.input.InputManagerGlobal") }
    private val input by lazy { inputClass.getMethod("getInstance").invoke(null) }
    private val submit by lazy {
        inputClass.getMethod("injectInputEvent",InputEvent::class.java,Integer.TYPE,Integer.TYPE)
    }
    private val setDisplay by lazy { MotionEvent::class.java.getMethod("setDisplayId",Integer.TYPE) }
    private fun uid(pkg:String, user:Int):Int {
        val binder=Class.forName("android.os.ServiceManager")
            .getMethod("getService",String::class.java).invoke(null,"package")
        val pm=Class.forName("android.content.pm.IPackageManager\$Stub")
            .getMethod("asInterface",IBinder::class.java).invoke(null,binder)
        return Class.forName("android.content.pm.IPackageManager")
            .getMethod("getPackageUid",String::class.java,java.lang.Long.TYPE,Integer.TYPE)
            .invoke(pm,pkg,0L,user) as Int
    }
    // Some desktop builds omit the focused app from the accessibility list.
    // Accept only the selected package in this user's foreground task. This
    // optional query returns geometry only and is never used on the input path.
    private val taskService by lazy {
        Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
    }
    private val focusedTask by lazy {
        Class.forName("android.app.IActivityTaskManager").getMethod("getFocusedRootTaskInfo")
    }
    override fun focusedBounds(pkg:String,expectedUid:Int):IntArray {
        val caller=Binder.getCallingUid()
        val identity=Binder.clearCallingIdentity()
        val empty=IntArray(0)
        try {
            val user=caller/100000
            if(caller%100000<10000 || expectedUid/100000!=user || expectedUid%100000<10000 ||
                pkg.length !in 3..255 || caller!=uid(SELF,user) || uid(pkg,user)!=expectedUid)return empty
            val task=focusedTask.invoke(taskService)?:return empty
            val cls=task.javaClass
            val top=cls.getField("topActivity").get(task) as? android.content.ComponentName ?:return empty
            if(top.packageName!=pkg || cls.getField("userId").getInt(task)!=user ||
                !cls.getField("visible").getBoolean(task))return empty
            val rect=cls.getField("bounds").get(task) as android.graphics.Rect
            val screen=cls.getField("displayId").getInt(task)
            val id=cls.getField("taskId").getInt(task)
            if(screen<0 || id<0 || rect.isEmpty)return empty
            return intArrayOf(screen,id,rect.left,rect.top,rect.right,rect.bottom)
        }catch(_:Exception){return empty}
        finally {Binder.restoreCallingIdentity(identity)}
    }
    @Synchronized override fun open(pkg:String,expectedUid:Int,screen:Int,left:Int,top:Int,width:Int,height:Int,client:IBinder):Int {
        val caller=Binder.getCallingUid()
        val identity=Binder.clearCallingIdentity()
        try {
            if(caller<10000 || caller!=uid(SELF,caller/100000)) return 1
            reset()
            if(pkg.length !in 3..255 || pkg=="moe.shizuku.privileged.api") return 2
            val wanted=uid(pkg,caller/100000)
            if(wanted%100000<10000 || wanted!=expectedUid || wanted/100000!=caller/100000) return 2
            if(screen<0 || left !in 0..32767 || top !in 0..32767 || width !in 2..32768 || height !in 2..32768) return 3
            if(input==null || submit.parameterCount!=3 || setDisplay.parameterCount!=1) return 4
            // Resolve event creation and display routing before the first command.
            val warm=MotionEvent.obtain(0L,0L,MotionEvent.ACTION_CANCEL,0f,0f,0)
            try { setDisplay.invoke(warm,screen) } finally { warm.recycle() }
            val onDeath=IBinder.DeathRecipient {
                synchronized(this@TouchBridge) { if(token===client) reset() }
            }
            client.linkToDeath(onDeath,0)
            token=client
            death=onDeath
            owner=caller
            target=wanted
            display=screen
            l=left; t=top; r=l+width; b=t+height
            return 0
        } catch(_:Exception) { reset(); return 4 }
        finally { Binder.restoreCallingIdentity(identity) }
    }
    @Synchronized override fun frame(action:Int,n:Int,ids:IntArray,xs:FloatArray,ys:FloatArray,time:Long,follow:Boolean,nextX:Float,nextY:Float):Boolean {
        if(owner!=Binder.getCallingUid() || target<0 || n !in 1..ControlMap.LIMIT ||
            minOf(ids.size,xs.size,ys.size)<n) return false
        val kind=action and 255
        val idx=action ushr 8
        if(idx !in 0 until n) return false
        when(kind) {
            MotionEvent.ACTION_DOWN -> if(count!=0 || n!=1) return false
            MotionEvent.ACTION_POINTER_DOWN -> if(count<1 || n!=count+1 || idx!=count) return false
            MotionEvent.ACTION_UP -> if(count!=1 || n!=1) return false
            MotionEvent.ACTION_POINTER_UP -> if(count!=n || n<2) return false
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> if(n!=count || idx!=0) return false
            else -> return false
        }
        if(follow && ((kind!=MotionEvent.ACTION_DOWN && kind!=MotionEvent.ACTION_POINTER_DOWN) ||
            !nextX.isFinite() || !nextY.isFinite() || nextX<l || nextX>=r || nextY<t || nextY>=b))return false
        var used=0
        for(i in 0 until n) {
            val id=ids[i]
            if(id !in 0 until ControlMap.SLOTS || used and (1 shl id)!=0 ||
                (i<count && props[i].id!=id) || !xs[i].isFinite() || !ys[i].isFinite() ||
                xs[i]<l || xs[i]>=r || ys[i]<t || ys[i]>=b) return false
            used=used or (1 shl id)
        }
        val identity=Binder.clearCallingIdentity()
        try {
            val now=SystemClock.uptimeMillis()
            stamp=time.coerceIn(stamp.coerceAtMost(now),now)
            if(count==0) down=stamp
            for(i in 0 until n) {
                props[i].id=ids[i]
                coords[i].apply {
                    x=xs[i]; y=ys[i]
                    pressure=if((kind==MotionEvent.ACTION_UP || kind==MotionEvent.ACTION_POINTER_UP) && idx==i) 0f else 1f
                }
            }
            count=n
            if(!submitEvent(action,stamp)) { reset(); return false }
            if(follow){
                // An initial down and the following stick offset share a single
                // IPC. Android still sees both events with the original timestamp.
                coords[idx].x=nextX; coords[idx].y=nextY
                if(!submitEvent(MotionEvent.ACTION_MOVE,stamp)){reset();return false}
            }
            if(kind==MotionEvent.ACTION_UP || kind==MotionEvent.ACTION_CANCEL) count=0
            if(kind==MotionEvent.ACTION_POINTER_UP) {
                count--
                for(i in idx until count) {
                    props[i].id=props[i+1].id
                    coords[i].copyFrom(coords[i+1])
                }
            }
            return true
        } catch(_:Exception) { reset(); return false }
        finally { Binder.restoreCallingIdentity(identity) }
    }
    private fun submitEvent(action:Int,time:Long):Boolean {
        val event=MotionEvent.obtain(down,time,action,count,props,coords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
        return try {
            setDisplay.invoke(event,display)
            // Confirm the destination on the first down. Then submit in order
            // without waiting for the receiving thread on every edge. The OS
            // still enforces the target UID on each individual event.
            val verify=!routed && action==MotionEvent.ACTION_DOWN
            val accepted=submit.invoke(input,event,if(verify) 1 else 0,target) as Boolean
            if(accepted && verify) routed=true
            accepted
        } finally { event.recycle() }
    }
    private fun reset() {
        if(count>0) runCatching { submitEvent(MotionEvent.ACTION_CANCEL,SystemClock.uptimeMillis()) }
        death?.let { d -> runCatching { token?.unlinkToDeath(d,0) } }
        routed=false; count=0; owner=-1; target=-1; display=-1; token=null; death=null; stamp=0
    }
    @Synchronized override fun close() {
        if(Binder.getCallingUid()!=owner) return
        val identity=Binder.clearCallingIdentity()
        try { reset() } finally { Binder.restoreCallingIdentity(identity) }
    }
    @Synchronized override fun destroy() {
        if(Binder.getCallingUid() !in intArrayOf(0,2000,owner)) return
        reset()
        exitProcess(0)
    }
}

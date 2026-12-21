package dev.oryx.map

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.content.*
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.*
import rikka.shizuku.Shizuku

class MapperService:AccessibilityService(), InputManager.InputDeviceListener {
    companion object {
        var current:MapperService?=null
            private set
        fun allowed()=runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }
    private val h=Handler(Looper.getMainLooper())
    private val devices by lazy { getSystemService(InputManager::class.java)!! }
    private val screens by lazy { getSystemService(DisplayManager::class.java)!! }
    private val power by lazy { getSystemService(PowerManager::class.java)!! }
    private val guard by lazy { getSystemService(KeyguardManager::class.java)!! }
    private var session:Link?=null
    private var panel:View?=null
    private var wm:WindowManager?=null
    private var editing=false
    private var mouse=false
    private var target:Target?=null
    private var profile=Profiles.PHONE
    private var map=ControlMap()
    private var pump:InputPump?=null
    private var closing=false
    private var lastMask=0
    private var swallowClick=false
    private var seen=false
    private var candidate:Target?=null
    private var stableAt=0L
    private val pauseKeys=mutableSetOf<Int>()
    private val armTimeout=Runnable { if(session!=null && !seen) { end(); hint("Janela não encontrada. Abra o jogo em primeiro plano e tente de novo.") } }
    private val screenOff=object:BroadcastReceiver(){
        override fun onReceive(c:Context,intent:Intent) { end() }
    }
    private val dead=Shizuku.OnBinderDeadListener { h.post { if(session!=null) {
        end(); hint("O Shizuku parou. Abra o serviço novamente.")
    } } }
    private data class Target(val id:Int,val display:Int,val box:Rect)

    override fun onServiceConnected() {
        super.onServiceConnected()
        current=this
        devices.registerInputDeviceListener(this,h)
        registerReceiver(screenOff,IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED)
        Shizuku.addBinderDeadListener(dead)
        listen(false,false,false)
    }

    private fun listen(windows:Boolean,keys:Boolean,pointer:Boolean) {
        val info=serviceInfo ?: return
        val flags=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        var wanted=info.flags and flags.inv()
        if(windows) wanted=wanted or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if(keys) wanted=wanted or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        val sources=if(pointer) InputDevice.SOURCE_MOUSE else 0
        val events=if(windows) AccessibilityEvent.TYPE_WINDOWS_CHANGED or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0
        if(info.motionEventSources!=sources || info.flags!=wanted || info.eventTypes!=events) {
            info.flags=wanted
            info.eventTypes=events
            info.motionEventSources=sources
            serviceInfo=info
        }
        mouse=pointer
    }

    private inner class Link(val lab:Boolean,var launch:(()->Unit)?):ServiceConnection {
        val args=Shizuku.UserServiceArgs(ComponentName(this@MapperService,TouchBridge::class.java))
            .processNameSuffix("touch").daemon(false).version(1)
        var api:ITouch?=null
        override fun onServiceConnected(name:ComponentName,binder:IBinder) {
            h.post {
                if(session!==this || !binder.pingBinder()) return@post
                api=ITouch.Stub.asInterface(binder)
                val start=launch
                launch=null
                runCatching {
                    listen(true,false,false)
                    start?.invoke()
                    recheck()
                }.onFailure { end(); hint("Não consegui abrir a janela. Confira a instalação.") }
            }
        }
        override fun onServiceDisconnected(name:ComponentName) {
            h.post { if(session===this){end();hint("Conexão com o Shizuku encerrada.")} }
        }
        fun release(){
            launch=null
            runCatching { Shizuku.unbindUserService(args,this,true) }
        }
    }
    fun startSession(lab:Boolean,launch:()->Unit) {
        if(!allowed()) { hint("Autorize o oryX no Shizuku."); return }
        if(session!=null || closing) { hint("A sessão anterior ainda está ativa.");return }
        val link=Link(lab,launch)
        session=link; seen=false; candidate=null
        Stats.clear()
        h.postDelayed(armTimeout,20000)
        runCatching { Shizuku.bindUserService(link.args,link) }
            .onFailure { end(); hint("Não foi possível iniciar o serviço do Shizuku.") }
    }
    fun sessionPending()=session!=null && !seen
    fun sessionActive()=session!=null
    private val inspect=Runnable { refresh() }
    private val guardTask=object:Runnable {
        override fun run() {
            if(session==null) return
            refresh()
            if(session!=null) h.postDelayed(this,800)
        }
    }
    fun recheck() {
        if(session==null) return
        h.removeCallbacks(inspect); h.post(inspect)
        if(!h.hasCallbacks(guardTask)) h.postDelayed(guardTask,800)
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        if(session==null || event==null) return
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED) recheck()
    }
    private fun findWindow(lab:Boolean):Target? {
        if(!power.isInteractive || guard.isDeviceLocked || lab && !BoardActivity.live) return null
        val sets=windowsOnAllDisplays
        val wanted=if(lab) SELF else GAME
        for(i in 0 until sets.size()) {
            val list=sets.valueAt(i)
            val win=list.firstOrNull { it.type==AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused && it.isActive } ?: continue
            if(list.any{it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD}) return null
            val sameWindow = target?.id==win.id && target?.display==sets.keyAt(i)
            if(!sameWindow && win.getRoot(0)?.packageName?.toString()!=wanted) continue
            val box=Rect()
            win.getBoundsInScreen(box)
            if(box.width()<100 || box.height()<100 || box.left<0 || box.top<0) return null
            return Target(win.id,sets.keyAt(i),box)
        }
        return null
    }
    private fun refresh() {
        val link=session?:return
        if(link.api==null) return
        val found=runCatching{findWindow(link.lab)}.getOrNull()
        if(found==null) {
            candidate=null
            if(seen) end()
            return
        }
        if(found==target) return
        // During launch Android can briefly expose the old window, a splash
        // screen or a rotated display. This delay applies only to setup.
        if(!seen) {
            val now=SystemClock.uptimeMillis()
            if(candidate!=found) { candidate=found; stableAt=now+240 }
            if(now<stableAt) {
                h.removeCallbacks(inspect)
                h.postAtTime(inspect,stableAt)
                return
            }
            candidate=null
        }
        pause(); removePanel()
        target=found
        seen=true
        h.removeCallbacks(armTimeout)
        profile=Profiles.selected(this)
        listen(true,true,false)
        showPanel(false)
    }
    private fun pause(after:()->Unit={}) {
        val old=pump
        pump=null
        lastMask=0
        swallowClick=false
        if(mouse) listen(session!=null,session!=null && target!=null,false)
        if(old==null) { after(); return }
        closing=true
        old.stop { closing=false; after() }
    }
    private fun activate() {
        val win=target?:return
        val link=session?:return
        val api=link.api?:return
        if(closing || pump!=null || editing) return
        if(runCatching{findWindow(link.lab)}.getOrNull()!=win){ end(); return }
        map=Profiles.read(this,profile)
        lateinit var pipe:InputPump
        pipe=InputPump(api,map,win.box,win.display,link.lab,{
            if(pump===pipe) {
                listen(true,true,true)
                showPanel(false)
            }
        },{message->
            if(pump===pipe) { pause(); showPanel(false); hint(message) }
        })
        pump=pipe
        pipe.start()
    }
    private fun toggle() {
        if(editing) return
        if(pump!=null){pause();showPanel(false)} else activate()
    }
    private fun removePanel() {
        panel?.let { runCatching { wm?.removeViewImmediate(it) } }
        panel=null; wm=null
    }
    private val clickRegions=ArrayList<Pair<View,()->Unit>>()
    private fun showPanel(edit:Boolean) {
        val win=target?:return
        val display=screens.getDisplay(win.display)?:run{end(); return}
        removePanel()
        clickRegions.clear()
        editing=edit
        val type=WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        try {
            val c=createDisplayContext(display).createWindowContext(type,null)
            val manager=c.getSystemService(WindowManager::class.java)!!
            val part=if(edit) {
                c.editor(profile,true){ saved ->
                    if(saved && BoardActivity.live) BoardActivity.update?.invoke()
                    showPanel(false)
                }
            } else c.row().apply {
                setPadding(c.dp(4),c.dp(3),c.dp(4),c.dp(3))
                background=c.shape(0xed101015.toInt(),16,BORDER)
                fun action(s:String,accent:Boolean=false,task:()->Unit) {
                    val b=c.btn(s,accent,task).apply {
                        textSize=12f; minHeight=0; setPadding(c.dp(10),0,c.dp(10),0)
                    }
                    put(b,WRAP,c.dp(33),gap=if(childCount>0) 4 else 0)
                    clickRegions.add(b to task)
                }
                action(if(mouse) "Pausar" else "Ativar",true){toggle()}
                action("Ajustar"){ pause(); showPanel(true) }
                action("Sair"){ end(); if(BoardActivity.live) BoardActivity.exit?.invoke() }
            }
            val flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            val box=win.box
            val lp=WindowManager.LayoutParams(if(edit) box.width() else WRAP,if(edit) box.height() else WRAP,type,flags,PixelFormat.TRANSLUCENT)
            lp.setFitInsetsTypes(0)
            lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            lp.gravity=Gravity.LEFT or Gravity.TOP
            if(!edit) part.measure(View.MeasureSpec.makeMeasureSpec(box.width(),View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(box.height(),View.MeasureSpec.AT_MOST))
            lp.x=if(edit) box.left else box.centerX()-part.measuredWidth/2
            lp.y=box.top+if(edit) 0 else c.dp(7)
            wm=manager
            panel=part
            manager.addView(part,lp)
        } catch(_:Exception) {
            end(); hint("Não consegui colocar o painel nessa tela. Tente em tela cheia.")
        }
    }
    override fun onKeyEvent(e:KeyEvent):Boolean {
        val code=e.keyCode
        val down=e.action==KeyEvent.ACTION_DOWN
        if(!down && pauseKeys.remove(code)) return true
        if(target==null || session==null) return false
        if(code==KeyEvent.KEYCODE_F8 || code==KeyEvent.KEYCODE_F9 || code==KeyEvent.KEYCODE_ESCAPE) {
            if(down && e.repeatCount==0) {
                pauseKeys.add(code)
                when(code) {
                    KeyEvent.KEYCODE_F8 -> toggle()
                    KeyEvent.KEYCODE_F9 -> { pause();showPanel(!editing) }
                    else -> { end(); if(BoardActivity.live) BoardActivity.exit?.invoke() }
                }
            }
            return true
        }
        if(!mouse || editing) return false
        if(e.isFromSource(InputDevice.SOURCE_MOUSE) && code==KeyEvent.KEYCODE_BACK) return true
        if(map.binding(code)<0 || !e.isFromSource(InputDevice.SOURCE_KEYBOARD)) return false
        if(e.repeatCount==0) pump?.key(code,down && !e.isCanceled,e.eventTime)
        return true
    }
    private val hit=Rect()
    private val loc=IntArray(2)
    override fun onMotionEvent(event:MotionEvent) {
        if(!mouse || !event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        val mask=mouseButtons(event)
        val x=event.rawX; val y=event.rawY
        if(mask and 1!=0 && lastMask==0) {
            for((v,task) in clickRegions) {
                v.getLocationOnScreen(loc)
                hit.set(loc[0],loc[1],loc[0]+v.width,loc[1]+v.height)
                if(hit.contains(x.toInt(),y.toInt())) {
                    swallowClick=true
                    h.post { if(v.isAttachedToWindow) task() }
                    break
                }
            }
        }
        lastMask=mask
        if(swallowClick) { if(mask==0) swallowClick=false;return }
        pump?.mouse(x,y,mask,event.eventTime)
    }
    fun end() {
        val link=session
        session=null
        candidate=null
        seen=false
        target=null
        h.removeCallbacks(armTimeout);h.removeCallbacks(inspect);h.removeCallbacks(guardTask)
        pause { link?.release() }
        removePanel()
        editing=false; swallowClick=false
        clickRegions.clear();pauseKeys.clear()
        listen(false,false,false)
    }
    override fun onInputDeviceRemoved(id:Int) {
        if(pump!=null){pause();showPanel(false)}
    }
    override fun onInputDeviceChanged(id:Int) {}
    override fun onInputDeviceAdded(id:Int) {}
    override fun onInterrupt(){end()}
    override fun onDestroy() {
        end()
        runCatching { unregisterReceiver(screenOff) }
        devices.unregisterInputDeviceListener(this)
        Shizuku.removeBinderDeadListener(dead)
        if(current===this) current=null
        super.onDestroy()
    }
}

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
    private var layer:PlayLayer?=null
    private var layerManager:WindowManager?=null
    private var capturing=false
    private var active=false
    private var compact=false
    private var fallback=false
    private val latched=IntArray(512)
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
        // Android can reconnect accessibility while an existing link is alive.
        if(current===this && session!=null){
            suspendWindow()
            listen(true,false,false)
            recheck()
            return
        }
        current=this
        devices.registerInputDeviceListener(this,h)
        registerReceiver(screenOff,IntentFilter(Intent.ACTION_SCREEN_OFF),Context.RECEIVER_NOT_EXPORTED)
        Shizuku.addBinderDeadListener(dead)
        listen(session!=null,false,false)
        if(session!=null)recheck()
    }

    private fun listen(windows:Boolean,keys:Boolean,pointer:Boolean) {
        val info=serviceInfo ?: AccessibilityServiceInfo().apply {feedbackType=AccessibilityServiceInfo.FEEDBACK_GENERIC}
        val flags=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        var wanted=info.flags and flags.inv()
        if(windows) wanted=wanted or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if(keys) wanted=wanted or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        val sources=if(pointer) InputDevice.SOURCE_MOUSE else 0
        val events=if(windows) AccessibilityEvent.TYPE_WINDOWS_CHANGED or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else AccessibilityEvent.TYPE_WINDOWS_CHANGED
        run {
            info.flags=wanted
            info.eventTypes=events
            info.motionEventSources=sources
            serviceInfo=info
        }
        mouse=pointer
    }

    private inner class Link(val launchScreen:Int,val lab:Boolean,val pkg:String,val uid:Int,var launch:(()->Unit)?):ServiceConnection {
        val args=Shizuku.UserServiceArgs(ComponentName(this@MapperService,TouchBridge::class.java))
            .processNameSuffix("touch").daemon(false).version(2)
        var api:ITouch?=null
        override fun onServiceConnected(name:ComponentName,binder:IBinder) {
            h.post {
                if(session!==this || !binder.pingBinder()) return@post
                android.util.Log.d("oryX","Service ready")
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
    fun startSession(lab:Boolean,launchScreen:Int=-1,launch:()->Unit) {
        if(!allowed()) { hint("Autorize o oryX no Shizuku."); return }
        if(session!=null || closing) { hint("A sessão anterior ainda está ativa.");return }
        val pkg=if(lab)SELF else Profiles.game(this)
        if(!lab && !Profiles.eligible(this,pkg)){hint("Escolha um jogo instalado e compatível.");return}
        val uid=runCatching{packageManager.getPackageUid(pkg,0)}.getOrNull()?:return
        val link=Link(launchScreen,lab,pkg,uid,launch)
        compact=false;fallback=false
        android.util.Log.d("oryX","Starting session")
        session=link; seen=false; candidate=null
        Stats.clear()
        Stats.label=if(lab)"Teste completo" else Profiles.title(this)
        h.postDelayed(armTimeout,if(pkg in Profiles.browsers)120000L else 20000L)
        runCatching { Shizuku.bindUserService(link.args,link) }
            .onFailure { end(); hint("Não foi possível iniciar o serviço do Shizuku.") }
    }
    fun sessionPending()=session!=null && !seen
    fun sessionActive()=session!=null
    private val inspect=Runnable { refresh() }
    private val guardTask=object:Runnable {
        override fun run() {
            if(session==null) return
            val info=serviceInfo
            if(info==null || info.eventTypes and AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED==0 ||
                info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS==0){
                listen(true,target!=null && !(capturing && map.fast),mouse)
            }
            refresh()
            if(session!=null) h.postDelayed(this,800)
        }
    }
    fun recheck() {
        if(session==null) return
        h.removeCallbacks(inspect); h.post(inspect)
        if(!h.hasCallbacks(guardTask)) h.postDelayed(guardTask,800)
    }
    private var appWindowId=-1
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        if(session==null || event==null) return
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event.windowId>=0){
            if(event.packageName?.toString()==session?.pkg)appWindowId=event.windowId
            else if(event.windowId==appWindowId)appWindowId=-1
        }
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED) recheck()
    }
    private fun findWindow(lab:Boolean):Target? {
        if(!power.isInteractive || guard.isDeviceLocked || lab && !BoardActivity.live) return null
        val sets=windowsOnAllDisplays
        val wanted=session?.pkg?:return null
        for(i in 0 until sets.size()) {
            val screen=sets.keyAt(i)
            val expected=session?.launchScreen?:-1
            if(expected>=0 && screen!=expected)continue
            val list=sets.valueAt(i)
            val win=if(capturing && target?.display==sets.keyAt(i)){
                // The active capture layer may take keyboard focus. Never route
                // to a different window underneath it, even within the same UID.
                val first=list.firstOrNull{it.type==AccessibilityWindowInfo.TYPE_APPLICATION}?:return null
                if(first.id!=target?.id || list.any{it.isFocused && it.type!=AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY && it.id!=first.id})return null
                first
            }else list.firstOrNull { it.type==AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused && (it.isActive || screen==expected && screen!=Display.DEFAULT_DISPLAY) } ?: continue
            if(list.any{it.type==AccessibilityWindowInfo.TYPE_INPUT_METHOD}) return null
            val sameWindow = target?.id==win.id && target?.display==sets.keyAt(i)
            if(!sameWindow){
                val root=win.getRoot(0)?:rootInActiveWindow?.takeIf{it.windowId==win.id}
                if(root!=null){
                    if(root.packageName?.toString()!=wanted)continue
                }else if(appWindowId!=win.id || win.id<0)continue
            }
            val box=Rect()
            win.getBoundsInScreen(box)
            if(box.width()<100 || box.height()<100 || box.left<0 || box.top<0) return null
            return Target(win.id,sets.keyAt(i),box)
        }
        return null
    }
    // Keep only the association with the selected game while another app has focus.
    // No key filter, overlay, pointer capture or pending contacts while suspended.
    fun suspendWindow() {
        if(!seen || target==null)return
        target=null
        candidate=null
        pause()
        removePanel()
        editing=false
        clickRegions.clear()
        pauseKeys.clear()
        listen(true,false,false)
    }
    private fun refresh() {
        val link=session?:return
        if(link.api==null) return
        val found=runCatching{findWindow(link.lab)}.getOrNull()
        if(link.pkg in Profiles.browsers && !seen)android.util.Log.d("oryX","Browser window detected="+(found!=null)+" event="+(appWindowId>=0))
        if(found==null) {
            candidate=null
            if(seen) suspendWindow()
            return
        }
        if(found==target) return
        // During launch Android can briefly expose the old window, a splash
        // screen or a rotated display. This delay applies only to setup.
        if(target==null) {
            val now=SystemClock.uptimeMillis()
            if(candidate!=found) { candidate=found; stableAt=now+240 }
            if(now<stableAt) {
                h.removeCallbacks(inspect)
                h.postAtTime(inspect,stableAt)
                return
            }
            candidate=null
        }
        if(target==null)fallback=false
        pause(); removePanel()
        target=found
        seen=true
        h.removeCallbacks(armTimeout)
        if(Profiles.game(this)!=link.pkg && !link.lab){end();return}
        profile=Profiles.selected(this)
        map=Profiles.read(this,profile)
        listen(true,true,false)
        showPanel(false)
    }
    private fun pause(after:()->Unit={}) {
        val old=pump
        pump=null
        active=false
        latched.fill(0)
        dropLayer()
        lastMask=0
        swallowClick=false
        if(mouse || old!=null) listen(session!=null,session!=null && target!=null,false)
        if(old==null) { after(); return }
        closing=true
        old.stop { closing=false; after() }
    }
    private fun activate() {
        val win=target?:return
        val link=session?:return
        val api=link.api?:return
        if(closing || pump!=null || editing) return
        if(runCatching{findWindow(link.lab)}.getOrNull()!=win){ suspendWindow(); return }
        map=Profiles.read(this,profile)
        lateinit var pipe:InputPump
        pipe=InputPump(api,map,win.box,win.display,link.pkg,link.uid,{
            if(pump===pipe) {
                active=true
                val want=map.capture && !fallback
                if(!installLayer(pipe,win,want) && want){
                    fallback=true
                    hint("Captura indisponível. Usando o cursor visível.")
                }
                // Captured keys go directly to the focused layer. Avoid the
                // accessibility round trip when the fast path has its own focus.
                listen(true,!(capturing && map.fast),!capturing)
                showPanel(false)
            }
        },{message->
            if(pump===pipe) { pause(); showPanel(false); hint(message) }
        })
        pump=pipe
        pipe.start()
    }
    private fun dropLayer(){
        val v=layer;layer=null;capturing=false
        if(v!=null){
            runCatching{if(v.hasPointerCapture())v.releasePointerCapture()}
            runCatching{layerManager?.removeViewImmediate(v)}
        }
        layerManager=null
    }
    private fun installLayer(pipe:InputPump,win:Target,hide:Boolean):Boolean{
        if(!hide && (map.invisible || !map.reticle && !map.telemetry && !map.showKeys))return true
        val display=screens.getDisplay(win.display)?:return false
        val type=WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        try{
            val c=createDisplayContext(display).createWindowContext(type,null)
            val manager=c.getSystemService(WindowManager::class.java)!!
            lateinit var v:PlayLayer
            v=PlayLayer(c,map,hide,pipe){
                if(layer===v && pump===pipe){
                    fallback=true
                    // On capture loss, release every contact. Never resume
                    // automatically when the user switches to another app.
                    if(runCatching { findWindow(session?.lab==true) }.getOrNull()!=win){
                        fallback=false
                        suspendWindow()
                    }else {
                    pause()
                    showPanel(false)
                    hint("Captura recusada ou interrompida. F8 tenta com o cursor visível.")
                    }
                }
            }
            if(hide && map.fast)v.setOnKeyListener{_,code,event->
                if(layer!==v || !active)false
                else if(code in KeyEvent.KEYCODE_F6..KeyEvent.KEYCODE_F9 || code==KeyEvent.KEYCODE_ESCAPE){
                    val copy=KeyEvent(event)
                    h.post{if(layer===v)onKeyEvent(copy)}
                    true
                }else onKeyEvent(event)
            }
            val f=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or (if(hide) WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            val b=win.box
            // A transparent full-screen window still costs a full composition on
            // some GPUs. A focused 2-pixel surface is sufficient for relative input.
            val hud=!map.invisible && (map.telemetry||map.showKeys)
            val reticle=!map.invisible && map.reticle
            val width=if(hud && reticle)b.width() else if(hud) minOf(b.width(),c.dp(280)) else if(reticle)c.dp(48) else 2
            val height=if(hud && reticle)b.height() else if(hud)c.dp(41) else if(reticle)c.dp(48) else 2
            val lp=WindowManager.LayoutParams(width,height,type,f,PixelFormat.TRANSLUCENT)
            lp.dimAmount=0f
            lp.setFitInsetsTypes(0)
            lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            lp.gravity=Gravity.LEFT or Gravity.TOP
            lp.x=if(reticle) b.centerX()-width/2 else b.left
            lp.y=if(reticle) b.centerY()-height/2 else b.top
            if(map.fast)lp.preferredRefreshRate=display.supportedModes.maxOfOrNull{it.refreshRate}?:0f
            layerManager=manager;layer=v;capturing=hide
            manager.addView(v,lp)
            return true
        }catch(_:Exception){dropLayer();return false}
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
        if(active && map.invisible && !edit)return
        val type=WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        try {
            val c=createDisplayContext(display).createWindowContext(type,null)
            val manager=c.getSystemService(WindowManager::class.java)!!
            val part=if(edit) {
                OverlayEditor(c,profile){ saved ->
                    if(saved){
                        map=Profiles.read(this,profile)
                        if(BoardActivity.live) BoardActivity.update?.invoke()
                    }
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
                if(compact)action("X",true){compact=false;showPanel(false)}
                else{
                    action(if(active)"Pausar" else "Ativar",true){toggle()}
                    action("Ajustar"){pause();showPanel(true)}
                    action("Sair"){end();if(BoardActivity.live)BoardActivity.exit?.invoke()}
                    action("−"){compact=true;showPanel(false)}
                }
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
            lp.title="oryX - Painel"
            lp.y=box.top+if(edit) 0 else if(session?.pkg.orEmpty() in Profiles.browsers)c.dp(68) else c.dp(7)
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
        if(code in KeyEvent.KEYCODE_F6..KeyEvent.KEYCODE_F9 || code==KeyEvent.KEYCODE_ESCAPE) {
            if(down && e.repeatCount==0) {
                pauseKeys.add(code)
                when(code) {
                    KeyEvent.KEYCODE_F6 -> if(!editing){compact=!compact;showPanel(false)}
                    KeyEvent.KEYCODE_F7 -> if(!editing){
                        pause()
                        val v=Profiles.next(this,profile)
                        map=Profiles.read(this,profile);fallback=false
                        if(BoardActivity.live)BoardActivity.update?.invoke()
                        compact=false;showPanel(false);hint("Perfil $v · F8 para ativar")
                    }
                    KeyEvent.KEYCODE_F8 -> toggle()
                    KeyEvent.KEYCODE_F9 -> {pause();compact=false;showPanel(!editing)}
                    else -> {end();if(BoardActivity.live)BoardActivity.exit?.invoke()}
                }
            }
            return true
        }
        if(editing)return (panel as? OverlayEditor)?.handle(e)==true
        if(!active)return false
        if(e.isFromSource(InputDevice.SOURCE_MOUSE) && code==KeyEvent.KEYCODE_BACK)return true
        if(code !in latched.indices || !e.isFromSource(InputDevice.SOURCE_KEYBOARD))return false
        val k=if(latched[code]!=0)latched[code] else map.resolve(code,Profiles.mods(e))
        if(map.binding(k)<0)return false
        if(e.repeatCount==0){
            latched[code]=if(down)k else 0
            pump?.key(k,down && !e.isCanceled,e.eventTime)
            if(down)layer?.key(k)
        }
        return true
    }
    private val hit=Rect()
    private val loc=IntArray(2)
    override fun onMotionEvent(event:MotionEvent) {
        if(!mouse || !event.isFromSource(InputDevice.SOURCE_MOUSE)) return
        if(event.actionMasked==MotionEvent.ACTION_SCROLL){
            pump?.wheel(event.getAxisValue(MotionEvent.AXIS_VSCROLL).compareTo(0f),event.eventTime)
            return
        }
        if(event.actionMasked==MotionEvent.ACTION_BUTTON_PRESS)layer?.key(-event.actionButton)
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
        android.util.Log.d("oryX","Session stopped")
        val link=session
        appWindowId=-1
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

package dev.oryx.map

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.os.*
import android.view.*
import android.widget.*
import kotlin.math.*

enum class BoardMode { PREVIEW, EDIT, LOCAL, LIVE }

class Board(c:Context,val map:ControlMap,val mode:BoardMode):View(c) {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    private val mini=mode==BoardMode.PREVIEW
    private val edit=mode==BoardMode.EDIT
    private val type=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    private var scale=1f
    private var grid:Shader?=null
    private var picked=-1
    private var offsetX=0f
    private var offsetY=0f
    private val touches=SparseTouches()
    private var local:PointerEngine?=null
    private var pointerX=-1f
    private var pointerY=-1f
    var onStartDrag:(()->Unit)?=null
    var onPick:((Int,Boolean)->Unit)?=null
    private var moving=false
    private val latched=IntArray(512)
    private var taps=0
    private var echoAt=0L
    private var echoX=0f
    private var echoY=0f
    private var echo=""
    private val buttonState=ButtonState()
    private val due=object:Runnable {
        override fun run(){
            local?.finishDue(SystemClock.uptimeMillis())
            nextRelease()
        }
    }
    private fun nextRelease(){
        if(map.minTouchMs<=0)return
        removeCallbacks(due)
        val next=local?.deadline()?:return
        if(next!=Long.MAX_VALUE)postAtTimeLocal(next)
    }
    private fun postAtTimeLocal(next:Long){
        postDelayed(due,maxOf(0L,next-SystemClock.uptimeMillis()))
    }
    private fun record(x:Float,y:Float){
        if(mode!=BoardMode.LOCAL && mode!=BoardMode.LIVE)return
        taps++
        echoAt=SystemClock.uptimeMillis()
        echoX=x;echoY=y
        val slot=map.x.indices.filter{map.enabled[it] && it!=5}.minByOrNull{
            hypot(map.x[it]*width-x,map.y[it]*height-y)
        }
        val tag=if(slot!=null && hypot(map.x[slot]*width-x,map.y[slot]*height-y)<.065f*min(width,height))
            Profiles.slot(slot,map) else "Tela"
        echo="$tag   ·   $taps "+if(taps==1)"toque" else "toques"
        postInvalidateDelayed(330)
    }
    private val lift=Runnable{local?.liftCamera(SystemClock.uptimeMillis())}
    private fun code(slot:Int):String=when(slot){
        0 -> (0..3).joinToString("") { Profiles.keyName(map.keys[it]) }.take(8)
        ControlMap.CAMERA -> if(map.xbox)"Mouse" else "FPS"
        else -> Profiles.keyName(map.keys[slot+3]).take(10)
    }
    private val cached=Array(ControlMap.SLOTS){code(it)}
    init {
        if(mini) {
            contentDescription="Posições dos controles. Toque para editar."
            clipToOutline=true
            background=c.shape(PANEL,18)
        }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        // Android may temporarily lay out a zero-width preview on rotation or
        // when a DeX window is being restored. Do not construct a zero-radius shader.
        if(w<2 || h<2) {
            scale=0f
            grid=null
            local=null
            touches.clear()
            return
        }
        scale=min(w/740f,h/342f)
        grid=RadialGradient(.56f*w,.5f*h,w*.65f,0xff21151d.toInt(),0xff101014.toInt(),Shader.TileMode.CLAMP)
        if(mode==BoardMode.LOCAL && w>1 && h>1) {
            touches.clear()
            local=PointerEngine(map,0,0,w,h) { action,n,ids,x,y,_ ->
                touches.clear()
                if((action and 255)==0 || (action and 255)==5)record(x[action ushr 8],y[action ushr 8])
                if((action and 255)!=MotionEvent.ACTION_CANCEL) for(i in 0 until n) {
                    if(!upAt(action,i)) touches.put(ids[i],x[i],y[i])
                }
                postInvalidateOnAnimation()
            }
        }
    }
    private fun upAt(action:Int,index:Int)=when(action and 255) {
        MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> index==action ushr 8
        else -> false
    }
    fun physicalKey(e:KeyEvent):Boolean {
        val engine=local ?: return false
        val k=e.keyCode
        if(k !in latched.indices)return false
        val down=e.action==KeyEvent.ACTION_DOWN
        val key=if(latched[k]!=0)latched[k] else map.resolve(k,Profiles.mods(e))
        if(!engine.mapped(key))return false
        if(e.repeatCount==0){
            latched[k]=if(down)key else 0
            engine.key(key,down && !e.isCanceled,e.eventTime)
            nextRelease()
        }
        return true
    }
    fun mouse(e:MotionEvent) {
        pointerX=e.x; pointerY=e.y
        if(e.actionMasked==MotionEvent.ACTION_SCROLL){
            local?.wheel(e.getAxisValue(MotionEvent.AXIS_VSCROLL).compareTo(0f),e.eventTime)
        }else local?.mouse(e.x,e.y,buttonState.read(e),e.eventTime)
        nextRelease()
        if(map.fps){removeCallbacks(lift);postDelayed(lift,if(map.xbox)64L else 100L)}
        postInvalidateOnAnimation()
    }
    fun resetInput() {
        removeCallbacks(lift);removeCallbacks(due);buttonState.reset();latched.fill(0)
        local?.cancel(SystemClock.uptimeMillis())
        touches.clear(); invalidate()
    }
    private class SparseTouches {
        val xs=FloatArray(32)
        val ys=FloatArray(32)
        var mask=0
        fun clear(){mask=0}
        fun down(id:Int)=mask and (1 shl id)!=0
        fun put(id:Int,x:Float,y:Float){
            if(id !in 0..31) return
            mask=mask or (1 shl id); xs[id]=x; ys[id]=y
        }
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(width<2 || height<2) return false
        if(mini) return super.onTouchEvent(e)
        if(edit) {
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    picked=-1;moving=false
                    var best=max(context.dp(34).toFloat(),scale*43)
                    for(i in map.x.indices.reversed()) {
                        if(!map.enabled[i]||i==5)continue
                        val x=map.x[i]*width-e.x
                        val y=map.y[i]*height-e.y
                        val d=hypot(x,y)
                        if(d<best) { best=d; picked=i; offsetX=x; offsetY=y }
                    }
                    if(picked>=0)onStartDrag?.invoke()
                }
                MotionEvent.ACTION_MOVE -> if(picked>=0) {
                    if(!moving && hypot(e.x+offsetX-map.x[picked]*width,e.y+offsetY-map.y[picked]*height)<context.dp(4))return true
                    moving=true
                    map.x[picked]=((e.x+offsetX)/width).coerceIn(.025f,.975f)
                    map.y[picked]=((e.y+offsetY)/height).coerceIn(.04f,.96f)
                }
                MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP -> {
                    val i=picked; picked=-1
                    if(i>=0 && (moving||e.actionMasked==MotionEvent.ACTION_UP))onPick?.invoke(i,moving)
                }
            }
        } else if(mode==BoardMode.LOCAL && e.isFromSource(InputDevice.SOURCE_MOUSE)) {
            mouse(e)
        } else {
            if(mode==BoardMode.LIVE) {
                // A mouse click delivered directly by Android is not a
                // mapped touch and must never count towards the measurement.
                if(!e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return true
                Stats.received.add(e.eventTime,SystemClock.uptimeMillis())
                if(e.actionMasked==MotionEvent.ACTION_DOWN || e.actionMasked==MotionEvent.ACTION_POINTER_DOWN)
                    record(e.getX(e.actionIndex),e.getY(e.actionIndex))
            }
            touches.clear()
            if(e.actionMasked!=MotionEvent.ACTION_CANCEL) for(i in 0 until e.pointerCount) {
                if(!upAt(e.action,i)) touches.put(e.getPointerId(i),e.getX(i),e.getY(i))
            }
        }
        postInvalidateOnAnimation()
        return true
    }
    private fun circle(c:Canvas,x:Float,y:Float,r:Float,shade:Int,line:Float=0f) {
        ink.color=shade
        ink.style=if(line>0) Paint.Style.STROKE else Paint.Style.FILL
        ink.strokeWidth=line
        c.drawCircle(x,y,r,ink)
    }
    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int) {
        ink.style=Paint.Style.FILL
        ink.color=color; ink.textAlign=Paint.Align.CENTER
        ink.typeface=type; ink.textSize=size
        c.drawText(s,x,y-(ink.descent()+ink.ascent())*.5f,ink)
    }
    fun reload(other:ControlMap){
        map.restore(other);for(i in cached.indices)cached[i]=code(i)
        invalidate()
    }
    override fun onDraw(canvas:Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        val s=scale
        if(s<=0f) return
        if(edit) canvas.drawColor(if(map.xbox)0x30000000 else 0x59000000)
        else if(mode==BoardMode.LIVE) canvas.drawColor(0xff101014.toInt())
        else {
            ink.style=Paint.Style.FILL; ink.shader=grid; ink.alpha=255
            canvas.drawRect(0f,0f,w,h,ink); ink.shader=null
            ink.color=0x25cec0cc
            val step=30*s
            for(i in -ceil(w/(2*step)).toInt()..ceil(w/(2*step)).toInt())
                for(j in -ceil(h/(2*step)).toInt()..ceil(h/(2*step)).toInt())
                    canvas.drawCircle(w/2+i*step,h/2+j*step,1.35f*s,ink)
        }
        val cx=w*.5f; val cy=h*.5f
        if(!edit) {
            circle(canvas,cx,cy,55*s,0x1aff6372,1.4f*s)
            circle(canvas,cx,cy,24*s,0x65ff5569,1.5f*s)
            circle(canvas,cx,cy,3.5f*s,RED)
            ink.color=BLUSH; ink.strokeWidth=2*s
            for(i in 0..3) { canvas.drawLine(cx+16*s,cy,cx+32*s,cy,ink); canvas.rotate(90f,cx,cy) }
        }
        for(i in map.x.indices) {
            if(!map.enabled[i]||i==5)continue
            val opacity=map.opacity[i]
            if(opacity<1f)canvas.saveLayerAlpha(0f,0f,w,h,(255*opacity).toInt())
            val x=w*map.x[i]; val y=h*map.y[i]
            val held=touches.down(i) || i==1 && touches.down(5)
            val shade=if(held) MINT else if(i==1 || i==0 || picked==i) RED else 0xffd6d5df.toInt()
            val radius=(if(i==0)39f else if(i==1 && !map.xbox)33f else 25f)*s*map.size[i]*(if(map.xbox).77f else 1f)
            if(i==0 || (map.xbox && i==ControlMap.CAMERA) || map.kind[i]==ControlMap.AIM || map.kind[i]==ControlMap.DRAG) {
                val maxRange=if(i==0) map.walkRadius*h else map.aimRadius*h
                val ring=if(edit) maxRange else max(maxRange,radius+12*s)
                circle(canvas,x,y,ring,(shade and 0xffffff) or 0x17_000000)
                circle(canvas,x,y,ring,(shade and 0xffffff) or 0x71_000000,1.5f*s)
            }
            if(i==0 && !edit && !map.xbox) {
                canvas.save()
                for(n in 0..3) {
                    ink.color=shade; ink.strokeWidth=2*s; ink.strokeCap=Paint.Cap.ROUND
                    canvas.drawLine(x-5*s,y-60*s,x,y-65*s,ink)
                    canvas.drawLine(x,y-65*s,x+5*s,y-60*s,ink)
                    canvas.rotate(90f,x,y)
                }
                canvas.restore()
            }
            circle(canvas,x,y,radius,if(held) MINT else if(i==1) RED else 0xe518171d.toInt())
            circle(canvas,x,y,radius,shade,1.8f*s)
            val legend=if(edit)code(i) else cached[i]
            text(canvas,legend,x,y,min(19f*s,radius*2.65f/max(1,legend.length)),if(i==1 || held) Color.BLACK else WHITE)
            if((edit || map.xbox && !mini) && (picked==-1 || i==picked) &&
                (!map.xbox || i !in 12..15 || picked==i)) {
                val tag=Profiles.slot(i,map)
                val fs=(if(map.xbox)11f else 14f)*s
                val ty=(y-radius-(if(map.xbox)9f else 16f)*s).coerceAtLeast(11*s)
                if(map.xbox){
                    val rw=fs*(tag.length*.31f+.55f)
                    ink.style=Paint.Style.FILL;ink.color=0xde101016.toInt()
                    canvas.drawRoundRect(x-rw,ty-fs*.65f,x+rw,ty+fs*.65f,fs*.35f,fs*.35f,ink)
                }
                text(canvas,tag,x,ty,fs,WHITE)
            }
            if(opacity<1f)canvas.restore()
        }
        for(i in 0..31) if(touches.down(i)) {
            val x=touches.xs[i]; val y=touches.ys[i]
            if(i<ControlMap.SLOTS) {
                ink.color=MINT; ink.strokeWidth=2*s
                canvas.drawLine(map.x[i]*w,map.y[i]*h,x,y,ink)
            }
            circle(canvas,x,y,10*s,MINT)
            circle(canvas,x,y,17*s,MINT,1.4f*s)
        }
        if(taps>0){
            if(SystemClock.uptimeMillis()-echoAt<320)circle(canvas,echoX,echoY,15*s,0xff94cdff.toInt(),2*s)
            text(canvas,echo,cx,h*.713f,13*s,0xff94cdff.toInt())
        }
        if(mode==BoardMode.LOCAL && pointerX>=0) circle(canvas,pointerX,pointerY,6*s,WHITE,2*s)
    }
}

class BoardActivity:Activity() {
    companion object {
        var live=false
        var update:(()->Unit)?=null
        var exit:(()->Unit)?=null
        const val EDIT="edit"
        const val LIVE="live"
    }
    private var board:Board?=null
    private val liveMode get()=intent.getBooleanExtra(LIVE,false)
    private val handler=Handler(Looper.getMainLooper())
    private var started=false
    private val startLab=Runnable {
        if(!liveMode || !live || isFinishing || isDestroyed || !hasWindowFocus() || started) return@Runnable
        val service=MapperService.current
        if(service==null || !MapperService.allowed()) {
            hint("Confira os acessos e abra o teste novamente.")
            return@Runnable
        }
        started=true
        service.startSession(true) {}
    }
    override fun onWindowFocusChanged(focus:Boolean) {
        super.onWindowFocusChanged(focus)
        handler.removeCallbacks(startLab)
        if(focus && liveMode && !started) handler.postDelayed(startLab,350)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.setDecorFitsSystemWindows(false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.post {
            if(!isFinishing && !isDestroyed) window.insetsController?.apply {
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.systemBars())
            }
        }
        val name=Profiles.selected(this)
        if(intent.getBooleanExtra(EDIT,false)) {
            setContentView(OverlayEditor(this,name){ finish() })
            return
        }
        val root=FrameLayout(this)
        val field=Board(this,Profiles.read(this,name),if(liveMode) BoardMode.LIVE else BoardMode.LOCAL)
        board=field
        if(field.map.fast){
            field.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_POINTER)
            window.attributes=window.attributes.apply{preferredRefreshRate=display?.supportedModes?.maxOfOrNull{it.refreshRate}?:0f}
        }
        root.addView(field,FrameLayout.LayoutParams(MATCH,MATCH))
        val back=btn("Voltar"){ finish() }
        root.addView(back,FrameLayout.LayoutParams(WRAP,dp(42),Gravity.TOP or Gravity.START).apply {
            leftMargin=dp(25); topMargin=dp(12)
        })
        val label=label(if(liveMode) "Teste de toques" else "Teste local  ·  Use o teclado e o mouse",14,SILVER,true)
        label.gravity=Gravity.CENTER
        if(liveMode) label.textSize=13f
        root.addView(label,FrameLayout.LayoutParams(MATCH,WRAP,Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
            bottomMargin=dp(10)
        })
        if(liveMode) handler.post(object:Runnable {
            override fun run(){
                val submitted=Stats.sent.snapshot()
                val arrival=Stats.received.snapshot()
                label.text=if(started && MapperService.current?.sessionActive()!=true)
                    "Sessão encerrada. Volte e abra o teste novamente."
                else if(submitted[0]==0L) "Aguarde o painel e ative com F8" else
                    "Envio  "+submitted[1]+" ms    ·    Recebimento  "+arrival[1]+" ms    ·    P95  "+arrival[2]+" ms"
                handler.postDelayed(this,500)
            }
        })
        setContentView(root)
    }
    override fun onResume() {
        super.onResume()
        if(liveMode) {
            live=true
            exit={finish()}
            update={
                val profile=Profiles.read(this,Profiles.selected(this))
                board?.let { view ->
                    view.reload(profile)
                    view.invalidate()
                }
            }
            MapperService.current?.recheck()
            if(!started && hasWindowFocus()) handler.postDelayed(startLab,350)
        }
    }
    override fun onPause() {
        handler.removeCallbacks(startLab)
        if(liveMode) { live=false;exit=null;update=null; if(isFinishing) MapperService.current?.end() else MapperService.current?.suspendWindow() }
        board?.resetInput()
        super.onPause()
    }
    override fun onDestroy(){ handler.removeCallbacksAndMessages(null); super.onDestroy() }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean {
        if(intent.getBooleanExtra(EDIT,false))return super.dispatchKeyEvent(event)
        if(event.keyCode==KeyEvent.KEYCODE_ESCAPE && event.action==KeyEvent.ACTION_DOWN) {
            finish(); return true
        }
        return board?.physicalKey(event)==true || super.dispatchKeyEvent(event)
    }
    override fun dispatchGenericMotionEvent(e:MotionEvent):Boolean {
        if(!liveMode && board!=null && e.isFromSource(InputDevice.SOURCE_MOUSE)) {
            board?.mouse(e)
            return true
        }
        return super.dispatchGenericMotionEvent(e)
    }
}

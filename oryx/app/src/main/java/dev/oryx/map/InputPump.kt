package dev.oryx.map

import android.graphics.Rect
import android.os.*
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/** One ordered display-priority worker. Only contiguous moves can coalesce.
 * Button edges and wheel detents never coalesce. No frame timer for input. */
class InputPump(
    private val remote:ITouch,private val profile:ControlMap,private val area:Rect,
    private val displayId:Int,private val pkg:String,private val uid:Int,
    private val ready:()->Unit,private val error:(String)->Unit
) {
    private class Sample {
        var type=0
        var code=0
        var down=false
        var x=0f
        var y=0f
        var stamp=0L
        var arrived=0L
    }
    private val lock=Any()
    private val queue=ArrayDeque<Sample>(100)
    private val free=ArrayDeque<Sample>(100).apply { repeat(12){add(Sample())} }
    private val main=Handler(Looper.getMainLooper())
    private val thread=HandlerThread("oryX-input",Process.THREAD_PRIORITY_DISPLAY).apply{start()}
    private val worker=Handler.createAsync(thread.looper)
    private val closed=AtomicBoolean()
    private var posted=false
    private var arrived=0L
    private val client=Binder()
    private val idBuf=Array(ControlMap.LIMIT+1){IntArray(it)}
    private val xBuf=Array(ControlMap.LIMIT+1){FloatArray(it)}
    private val yBuf=Array(ControlMap.LIMIT+1){FloatArray(it)}
    private var pending=-1
    private var pendingN=0
    private var pendingAt=0L
    private fun send(action:Int,n:Int,time:Long,follow:Boolean=false,x:Float=0f,y:Float=0f){
        if(closed.get())return
        check(remote.frame(action,n,idBuf[n],xBuf[n],yBuf[n],time,follow,x,y))
        val done=SystemClock.uptimeMillis()
        Stats.engine.add(arrived,done)
        Stats.system.add(time,arrived)
        Stats.sent.add(time,done)
    }
    private fun flush(){
        if(pending>=0){send(pending,pendingN,pendingAt);pending=-1}
    }
    private val engine=PointerEngine(profile,area.left,area.top,area.width(),area.height()) { action,n,ids,x,y,time ->
        if(pending>=0 && action==PointerEngine.MOTION && n==pendingN && time==pendingAt){
            send(pending,n,time,true,x[n-1],y[n-1]);pending=-1
        }else{
            flush()
            ids.copyInto(idBuf[n],endIndex=n);x.copyInto(xBuf[n],endIndex=n);y.copyInto(yBuf[n],endIndex=n)
            if(profile.fast && (action and 255==PointerEngine.PRESS || action and 255==PointerEngine.JOIN)){
                pending=action;pendingN=n;pendingAt=time
            }else send(action,n,time)
        }
    }
    fun start() {
        worker.post {
            if(closed.get())return@post
            val status=runCatching {
                remote.open(pkg,uid,displayId,area.left,area.top,area.width(),area.height(),client)
            }.getOrDefault(-1)
            if(status==0) main.post { if(!closed.get())ready() }
            else fail(when(status){
                2 -> "O app selecionado mudou ou está indisponível."
                3 -> "A janela está fora da área visível. Maximize e tente de novo."
                else -> "O Android recusou os toques ($status). Confira o Shizuku."
            })
        }
    }
    fun key(code:Int,down:Boolean,stamp:Long)=offer(0,code,down,0f,0f,stamp)
    fun mouse(x:Float,y:Float,buttons:Int,stamp:Long,relative:Boolean=false)=offer(if(relative)2 else 1,buttons,false,x,y,stamp)
    fun wheel(sign:Int,stamp:Long)=offer(3,sign,false,0f,0f,stamp)
    fun direct(x:Float,y:Float,mask:Int,stamp:Long)=offer(4,mask,false,x,y,stamp)
    fun switchMode()=offer(5,0,false,0f,0f,SystemClock.uptimeMillis())
    private var previousMask=0
    private fun offer(type:Int,code:Int,down:Boolean,x:Float,y:Float,stamp:Long) {
        val arrival=SystemClock.uptimeMillis()
        val pointer=type==1||type==2||type==4
        synchronized(lock) {
            if(closed.get())return
            val last=queue.peekLast()
            if(pointer && last!=null && last.type==type && last.code==code && !last.down){
                if(type==2){last.x+=x;last.y+=y}else{last.x=x;last.y=y}
                last.stamp=stamp;last.arrived=arrival
                return
            }
            if(queue.size>=96){fail("Entrada sobrecarregada. Controle pausado.");return}
            val item=free.pollFirst()?:Sample()
            item.type=type;item.code=code;item.down=if(pointer) code!=previousMask else down
            if(pointer || type==5)previousMask=code
            item.x=x;item.y=y;item.stamp=stamp;item.arrived=arrival
            queue.addLast(item)
            if(!posted){posted=true;worker.post(drain)}
        }
    }
    private var scheduled=Long.MAX_VALUE
    private val release=Runnable{
        if(!closed.get())try{
            scheduled=Long.MAX_VALUE
            arrived=SystemClock.uptimeMillis()
            engine.finishDue(arrived)
            scheduleRelease()
        }catch(_:Exception){fail("Liberação interrompida. Confira a janela.")}
    }
    private fun scheduleRelease(){
        val next=engine.deadline()
        if(scheduled==next)return
        if(scheduled!=Long.MAX_VALUE)worker.removeCallbacks(release)
        scheduled=next
        if(next!=Long.MAX_VALUE)worker.postAtTime(release,next)
    }
    private val idle=Runnable {
        if(!closed.get())try{
            arrived=SystemClock.uptimeMillis()
            engine.liftCamera(arrived)
        }catch(_:Exception){fail("Câmera pausada. Confira o foco da janela.")}
    }
    private val drain=Runnable {
        try{
            while(!closed.get()){
                val s=synchronized(lock){
                    val first=queue.pollFirst()
                    if(first==null)posted=false
                    first
                }?:break
                arrived=s.arrived
                when(s.type){
                    0->engine.key(s.code,s.down,s.stamp)
                    1->engine.mouse(s.x,s.y,s.code,s.stamp)
                    2->engine.relative(s.x,s.y,s.code,s.stamp)
                    3->engine.wheel(s.code,s.stamp)
                    4->engine.direct(s.x,s.y,s.code,s.stamp)
                    5->{worker.removeCallbacks(idle);engine.cancel(s.stamp)}
                }
                flush()
                if(profile.minTouchMs>0)scheduleRelease()
                if(profile.fps && s.type in 1..2 && (s.type==1 || s.x!=0f || s.y!=0f)){
                    worker.removeCallbacks(idle);worker.postDelayed(idle,if(profile.xbox)64L else 100L)
                }
                synchronized(lock){free.add(s)}
            }
        }catch(_:Exception){fail("O Android recusou o toque. Confira o foco e o Shizuku.")}
    }
    private fun fail(msg:String){
        if(!closed.get()){stop();main.post{error(msg)}}
    }
    fun stop(after:()->Unit={}){
        if(!closed.compareAndSet(false,true)){main.post{after()};return}
        worker.removeCallbacks(idle)
        worker.removeCallbacks(release)
        worker.post {
            runCatching{remote.close()}
            thread.quitSafely();main.post{after()}
        }
    }
}
object Stats {
    var label=""
    val engine=Latency()
    val system=Latency()
    val sent=Latency()
    val received=Latency()
    fun clear(){engine.reset();system.reset();sent.reset();received.reset()}
    fun summary(meter:Latency):String {
        val (n,p50,p95)=meter.snapshot()
        return if(n==0L) "Aguardando comandos" else "Mediana ${p50} ms  ·  P95 ${p95} ms  ·  n=$n"
    }
}

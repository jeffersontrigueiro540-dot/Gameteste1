package dev.oryx.map

import android.graphics.Rect
import android.os.*
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/** One ordered worker for all buttons and movement. A slower system can only
 * replace consecutive mouse moves with the same mask, never a press or release. */
class InputPump(
    private val remote:ITouch, private val profile:ControlMap, private val area:Rect,
    private val displayId:Int, private val lab:Boolean,
    private val ready:()->Unit, private val error:(String)->Unit
) {
    private class Sample {
        var mouse=false
        var code=0
        var down=false
        var x=0f
        var y=0f
        var stamp=0L
        var arrived=0L
    }
    private val lock=Any()
    private val queue=ArrayDeque<Sample>()
    private val free=ArrayDeque<Sample>()
    private val main=Handler(Looper.getMainLooper())
    private val thread=HandlerThread("oryX-input", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val worker=Handler.createAsync(thread.looper)
    private val closed=AtomicBoolean()
    private var posted=false
    private var arrived=0L
    private val client=Binder()
    private val engine=PointerEngine(profile,area.left,area.top,area.width(),area.height()) { action,n,ids,x,y,time ->
        if(!closed.get()) {
            check(remote.frame(action,n,ids,x,y,time))
            val done=SystemClock.uptimeMillis()
            Stats.engine.add(arrived,done)
            Stats.system.add(time,arrived)
            Stats.sent.add(time,done)
        }
    }
    fun start() {
        worker.post {
            if(closed.get()) return@post
            val status=runCatching {
                remote.open(lab,displayId,area.left,area.top,area.width(),area.height(),client)
            }.getOrDefault(-1)
            if(status==0) main.post { if(!closed.get()) ready() }
            else fail(when(status){
                2 -> "Brawl Stars não foi encontrado neste perfil."
                3 -> "A janela está fora da área visível. Maximize e tente de novo."
                else -> "Não foi possível iniciar os toques ($status). Confira o Shizuku e a versão do Android."
            })
        }
    }
    fun key(code:Int,down:Boolean,stamp:Long)=offer(false,code,down,0f,0f,stamp)
    fun mouse(x:Float,y:Float,buttons:Int,stamp:Long)=offer(true,buttons,false,x,y,stamp)
    private fun offer(mouse:Boolean,code:Int,down:Boolean,x:Float,y:Float,stamp:Long) {
        val arrival=SystemClock.uptimeMillis()
        synchronized(lock) {
            if(closed.get()) return
            val last=queue.peekLast()
            if(mouse && last!=null && last.mouse && last.code==code && !last.down) {
                last.x=x;last.y=y;last.stamp=stamp;last.arrived=arrival
                return
            }
            if(queue.size>=96) {
                fail("Entrada sobrecarregada. Controle pausado.")
                return
            }
            val item=free.pollFirst()?:Sample()
            item.mouse=mouse; item.code=code; item.down=if(mouse) code!=previousMask else down
            if(mouse) previousMask=code
            item.x=x; item.y=y; item.stamp=stamp; item.arrived=arrival
            queue.addLast(item)
            if(!posted) { posted=true; worker.post(drain) }
        }
    }
    private var previousMask=0
    private val drain=Runnable {
        try {
            while(!closed.get()) {
                val s=synchronized(lock) {
                    val first=queue.pollFirst()
                    if(first==null) posted=false
                    first
                } ?: break
                arrived=s.arrived
                if(s.mouse) engine.mouse(s.x,s.y,s.code,s.stamp) else engine.key(s.code,s.down,s.stamp)
                synchronized(lock) { free.add(s) }
            }
        } catch(_:Exception) {
            fail("O Android recusou o toque. Confira o foco da janela e o Shizuku.")
        }
    }
    private fun fail(msg:String) {
        if(!closed.get()) { stop(); main.post { error(msg) } }
    }
    fun stop(after:()->Unit={}) {
        if(!closed.compareAndSet(false,true)) { main.post { after() }; return }
        worker.post {
            runCatching { remote.close() }
            thread.quitSafely()
            main.post { after() }
        }
    }
}

object Stats {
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

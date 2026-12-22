package dev.oryx.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

/** Optional, non-touchable pointer-capture surface. No global pointer settings. */
class PlayLayer(
    c:Context,private val map:ControlMap,private val useCapture:Boolean,
    private val pipe:InputPump,private val box:Rect,
    private val hitPanel:(Float,Float,Int)->Boolean,private val failed:()->Unit
):View(c) {
    private val art=CursorArt()
    private val state=ButtonState()
    private var free=false
    private var mx=box.width()*.5f
    private var my=box.height()*.5f
    private var pressed=false
    private var maskBefore=0
    private var waitForRelease=false
    fun cursor(open:Boolean){
        free=open
        pressed=false
        waitForRelease=maskBefore!=0
        invalidate()
    }
    private var acquired=false
    private var requested=false
    var lastKey=""
    private var meter=""
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val color=intArrayOf(MINT,WHITE,BLUSH)[map.crossColor]
    private val deadline=Runnable {if(isAttachedToWindow && !hasPointerCapture())failed()}
    private val tick=object:Runnable{
        override fun run(){
            if(!isAttachedToWindow)return
            val sample=Stats.sent.snapshot()
            meter=if(sample[0]==0L)"Aguardando entrada" else "Envio  "+sample[1]+" ms    P95  "+sample[2]+" ms"
            invalidate()
            postDelayed(this,1000)
        }
    }
    private val clearKey=Runnable{lastKey="";invalidate()}
    init{
        setBackgroundColor(Color.TRANSPARENT)
        isFocusable=useCapture
        isFocusableInTouchMode=useCapture
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        if(map.fast)requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_TRACKBALL or InputDevice.SOURCE_CLASS_POINTER)
    }
    fun key(code:Int){
        if(!map.showKeys || map.invisible)return
        lastKey=Profiles.keyName(code)
        invalidate()
        removeCallbacks(clearKey);postDelayed(clearKey,500)
    }
    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        if(map.telemetry && !map.invisible)post(tick)
        if(useCapture){requestFocus();postDelayed(deadline,1500)}
    }
    override fun onWindowFocusChanged(focus:Boolean) {
        super.onWindowFocusChanged(focus)
        if(!useCapture)return
        if(focus && !requested){
            requested=true
            post { if(isAttachedToWindow && hasWindowFocus())runCatching{requestPointerCapture()}.onFailure{failed()} }
        }else if(!focus && acquired)post { if(isAttachedToWindow && !hasWindowFocus())failed() }
    }
    override fun onPointerCaptureChange(captured:Boolean){
        super.onPointerCaptureChange(captured)
        if(captured){acquired=true;removeCallbacks(deadline)}
        else if(acquired)post { if(isAttachedToWindow && !hasPointerCapture())failed() }
    }
    override fun onCapturedPointerEvent(e:MotionEvent):Boolean {
        if(!useCapture || !isAttachedToWindow || !hasWindowFocus())return false
        if(e.actionMasked==MotionEvent.ACTION_SCROLL){
            if(!free)pipe.wheel(e.getAxisValue(MotionEvent.AXIS_VSCROLL).compareTo(0f),e.eventTime)
            return true
        }
        val mask=state.read(e)
        maskBefore=mask
        if(waitForRelease){
            if(mask==0){waitForRelease=false;hitPanel(0f,0f,0)}
            return true
        }
        if(e.actionMasked==MotionEvent.ACTION_BUTTON_PRESS)key(-e.actionButton)
        var dx=0f;var dy=0f
        if(e.actionMasked==MotionEvent.ACTION_MOVE || e.actionMasked==MotionEvent.ACTION_HOVER_MOVE){
            val trackpad=e.isFromSource(InputDevice.SOURCE_TOUCHPAD)
            val xAxis=if(trackpad)MotionEvent.AXIS_RELATIVE_X else MotionEvent.AXIS_X
            val yAxis=if(trackpad)MotionEvent.AXIS_RELATIVE_Y else MotionEvent.AXIS_Y
            dx=e.getAxisValue(xAxis);dy=e.getAxisValue(yAxis)
            for(i in 0 until e.historySize){
                dx+=e.getHistoricalAxisValue(xAxis,i);dy+=e.getHistoricalAxisValue(yAxis,i)
            }
        }
        if(free){
            if(!dx.isFinite() || !dy.isFinite())return true
            mx=(mx+dx*map.cursorSpeed).coerceIn(0f,box.width()-1f)
            my=(my+dy*map.cursorSpeed).coerceIn(0f,box.height()-1f)
            pressed=mask and 1!=0
            val x=box.left+mx
            val y=box.top+my
            if(!hitPanel(x,y,mask))pipe.direct(x,y,mask,e.eventTime)
            postInvalidateOnAnimation()
        }else pipe.mouse(dx,dy,mask,e.eventTime,true)
        return true
    }
    override fun onDetachedFromWindow(){
        removeCallbacks(deadline);removeCallbacks(tick);removeCallbacks(clearKey)
        super.onDetachedFromWindow()
    }
    override fun onDraw(canvas:Canvas){
        val d=resources.displayMetrics.density
        if(free){
            art.draw(canvas,map,mx,my,d,pressed)
            return
        }
        if(map.invisible)return
        if(map.reticle){
            val x=width*.5f;val y=height*.5f
            val r=map.crossSize*d*.5f
            paint.color=color;paint.strokeWidth=1.7f*d
            canvas.drawCircle(x,y,1.4f*d,paint)
            canvas.save()
            repeat(4){canvas.drawLine(x+r*.42f,y,x+r,y,paint);canvas.rotate(90f,x,y)}
            canvas.restore()
        }
        if(meter.isNotEmpty()||lastKey.isNotEmpty()){
            paint.textSize=12*d
            val text=listOf(meter,lastKey).filter{it.isNotEmpty()}.joinToString("   ·   ")
            paint.color=0xd8121217.toInt()
            canvas.drawRoundRect(10*d,8*d,30*d+paint.measureText(text),35*d,12*d,12*d,paint)
            paint.color=WHITE;canvas.drawText(text,20*d,26*d,paint)
        }
    }
}

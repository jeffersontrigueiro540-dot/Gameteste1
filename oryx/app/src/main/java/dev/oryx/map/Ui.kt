package dev.oryx.map

import android.app.Activity
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.*
import android.widget.*
import kotlin.math.roundToInt

const val WHITE=-0x50503
val RED=0xffff495f.toInt()
val BLUSH=0xffff7182.toInt()
val SILVER=0xffb5b5be.toInt()
val BORDER=0xff2b2b32.toInt()
val PANEL=0xff131316.toInt()
val TILE=0xff202025.toInt()
val MINT=0xff6be8b5.toInt()
const val MATCH=ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP=ViewGroup.LayoutParams.WRAP_CONTENT
fun Context.dp(v:Int)=(v*resources.displayMetrics.density).roundToInt()
fun Context.shape(fill:Int,rad:Int=14,stroke:Int=0)=GradientDrawable().also {
    it.cornerRadius=dp(rad).toFloat()
    it.setColor(fill)
    if(stroke!=0) it.setStroke(dp(1).coerceAtLeast(1),stroke)
}
fun View.tap(fill:Int=TILE,r:Int=14,border:Int=0,task:()->Unit) {
    background=RippleDrawable(ColorStateList.valueOf(0x32ffffff),context.shape(fill,r,border),null)
    isFocusable=true
    setOnClickListener { task() }
}
fun Context.label(value:String,size:Int=15,color:Int=WHITE,bold:Boolean=false) = TextView(this).apply {
    text=value; textSize=size.toFloat()
    includeFontPadding=false
    setTextColor(color)
    gravity=Gravity.CENTER_VERTICAL
    typeface=Typeface.create(if(bold) "sans-serif-medium" else "sans-serif",Typeface.NORMAL)
}
fun Context.btn(value:String,primary:Boolean=false,task:()->Unit)=label(value,15,if(primary) Color.BLACK else WHITE,true).apply {
    gravity=Gravity.CENTER
    minHeight=dp(49)
    setPadding(dp(11),dp(6),dp(11),dp(6))
    tap(if(primary) RED else TILE,15,task=task)
    accessibilityDelegate=object:View.AccessibilityDelegate(){
        override fun onInitializeAccessibilityNodeInfo(host:View,info:android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host,info)
            info.className="android.widget.Button"
        }
    }
}
fun Context.row()=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
fun Context.column()=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
fun LinearLayout.put(child:View,w:Int=MATCH,h:Int=WRAP,weight:Float=0f,gap:Int=0) {
    addView(child,LinearLayout.LayoutParams(w,h,weight).apply{
        if(orientation==LinearLayout.VERTICAL) topMargin=context.dp(gap) else marginStart=context.dp(gap)
    })
}
fun LinearLayout.gap(height:Int) {
    if(orientation==LinearLayout.VERTICAL) put(Space(context),1,context.dp(height))
    else put(Space(context),context.dp(height),1)
}
fun Context.hint(msg:String) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show() }
fun Activity.insets(root:View) {
    window.setDecorFitsSystemWindows(false)
    root.setOnApplyWindowInsetsListener { view,i ->
        val a=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        view.setPadding(a.left,a.top,a.right,a.bottom)
        i
    }
}

class Glyph(c:Context,val icon:String,val shade:Int=WHITE):View(c) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=shade; style=Paint.Style.STROKE; strokeWidth=1.85f
        strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND
    }
    override fun onDraw(canvas:Canvas) {
        canvas.scale(width/24f,height/24f)
        with(canvas) {
            when(icon) {
                "phone" -> {
                    drawRoundRect(5.5f,2f,18.5f,22f,3f,3f,pen)
                    drawLine(11f,18.5f,13f,18.5f,pen)
                }
                "dex" -> {
                    drawRoundRect(2f,3f,22f,17f,2.5f,2.5f,pen)
                    drawLine(12f,17f,12f,21f,pen);drawLine(8f,21f,16f,21f,pen)
                }
                "keyboard" -> {
                    drawRoundRect(1f,5f,23f,19f,3f,3f,pen)
                    for(y in 9..12 step 3) for(x in 5..19 step 3) drawPoint(x.toFloat()+1,y.toFloat(),pen)
                    drawLine(8f,15.5f,16f,15.5f,pen)
                }
                "sliders" -> {
                    drawLine(3f,7f,7f,7f,pen); drawLine(12f,7f,21f,7f,pen)
                    drawLine(3f,17f,13f,17f,pen); drawLine(18f,17f,21f,17f,pen)
                    drawCircle(9.5f,7f,2.5f,pen); drawCircle(15.5f,17f,2.5f,pen)
                }
                "arrow" -> { drawLine(9f,6f,15f,12f,pen); drawLine(15f,12f,9f,18f,pen) }
                "pulse" -> {
                    drawPath(Path().apply {
                        moveTo(2f,12f); lineTo(6f,12f); lineTo(10f,3f); lineTo(14f,21f); lineTo(18f,12f); lineTo(22f,12f)
                    },pen)
                }
            }
        }
    }
}

fun LinearLayout.range(title:String,lo:Int,hi:Int,current:Int,unit:String="%",change:(Int)->Unit){
    val c=context
    val line=c.row()
    val value=c.label("$current$unit",14,BLUSH,true)
    line.put(c.label(title,14),0,WRAP,1f)
    line.put(value,WRAP,WRAP)
    put(line,gap=14)
    val seek=SeekBar(c)
    seek.min=lo;seek.max=hi;seek.progress=current
    seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
        override fun onStartTrackingTouch(s:SeekBar){}
        override fun onStopTrackingTouch(s:SeekBar){}
        override fun onProgressChanged(s:SeekBar,p:Int,user:Boolean){
            if(user){value.text="$p$unit";change(p)}
        }
    })
    put(seek,h=c.dp(40))
}
fun LinearLayout.choice(title:String,initial:Boolean,changed:(Boolean)->Unit){
    val c=context
    val r=c.row()
    val state=c.label("",13,MINT,true)
    var on=initial
    fun draw(){state.text=if(on)"Ligado" else "Desligado";state.setTextColor(if(on)MINT else SILVER)}
    draw()
    r.setPadding(c.dp(11),c.dp(10),c.dp(11),c.dp(10))
    r.put(c.label(title,14,WHITE,true),0,WRAP,1f)
    r.put(state,WRAP,WRAP,gap=5)
    r.tap(TILE,12){on=!on;draw();changed(on)}
    put(r,gap=8)
}
fun LinearLayout.mouseChoices(choose:(Int)->Unit){
    val c=context
    for(items in listOf(intArrayOf(-1,-2,-4,-8,-16),intArrayOf(-32,-64,59,113))){
        val line=c.row()
        items.forEachIndexed {i,k->
            line.put(c.btn(Profiles.keyName(k)){choose(k)}.apply{setPadding(0,0,0,0);textSize=13f},0,c.dp(40),1f,if(i==0)0 else 4)
        }
        put(line,gap=6)
    }
}

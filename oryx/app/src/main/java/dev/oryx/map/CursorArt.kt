package dev.oryx.map

import android.content.Context
import android.graphics.*
import android.view.View

/** The tip (or centre on circular styles) is the touch coordinate. */
class CursorArt {
    companion object {
        val shapes=listOf("Seta","Anel","Cruz","Ponto")
        val names=listOf("Branco","Verde","Rosa","Amarelo","Azul")
        fun ink(i:Int):Int=palette[i]
        private val palette=intArrayOf(Color.WHITE,MINT,BLUSH,0xffffdb5c.toInt(),0xff62caff.toInt())
    }
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
    }
    private val arrow=Path().apply{
        moveTo(0f,0f);lineTo(1.5f,21.2f);lineTo(6.4f,16.4f)
        lineTo(10.5f,24f);lineTo(14.4f,21.8f);lineTo(10.3f,14.5f)
        lineTo(17.4f,13.8f);close()
    }
    fun draw(c:Canvas,map:ControlMap,x:Float,y:Float,d:Float,pressed:Boolean){
        val color=palette[map.cursorColor]
        c.save()
        c.translate(x,y)
        if(pressed){
            brush.style=Paint.Style.FILL
            brush.color=(color and 0xffffff) or 0x49000000
            c.drawCircle(0f,0f,d*16f,brush)
            brush.style=Paint.Style.STROKE;brush.strokeWidth=d*1.6f
            brush.color=color;c.drawCircle(0f,0f,d*15f,brush)
        }
        val scale=map.cursorSize*d/24f
        c.scale(scale,scale)
        for(pass in 0..1) {
            val edge=pass==0
            brush.color=if(edge)0xff12121a.toInt() else color
            brush.style=Paint.Style.STROKE
            brush.strokeWidth=if(edge)4.7f else 2.2f
            when(map.cursorStyle){
                0->{if(!edge)brush.style=Paint.Style.FILL;c.drawPath(arrow,brush)}
                1->{c.drawCircle(0f,0f,9f,brush);c.drawPoint(0f,0f,brush)}
                2->{
                    repeat(4){c.drawLine(4f,0f,11f,0f,brush);c.rotate(90f)}
                    c.drawPoint(0f,0f,brush)
                }
                else->{brush.style=Paint.Style.FILL;c.drawCircle(0f,0f,if(edge)6f else 4.3f,brush)}
            }
        }
        c.restore()
    }
}

class CursorPreview(c:Context,private val map:ControlMap):View(c){
    private val art=CursorArt()
    init{background=c.shape(0xff0c0c12.toInt(),14,BORDER);contentDescription="Amostra da seta. Toque para trocar."}
    override fun onDraw(canvas:Canvas){
        val d=resources.displayMetrics.density
        val offset=if(map.cursorStyle==0)d*map.cursorSize else 0f
        art.draw(canvas,map,width*.5f-offset*.35f,height*.5f-offset*.5f,d,isPressed)
    }
}

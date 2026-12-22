package dev.oryx.map

import android.content.Context
import android.graphics.Color
import android.view.*
import android.widget.*
import java.util.ArrayDeque
import kotlin.math.roundToInt

/** Same editor in the activity and in the touchable (non-key-focusable) F9 window. */
class OverlayEditor(c:Context,private val profile:String,private val finishEdit:(Boolean)->Unit):FrameLayout(c) {
    private val m=Profiles.read(c,profile)
    private val board=Board(c,m,BoardMode.EDIT)
    private val history=ArrayDeque<ControlMap>()
    private val future=ArrayDeque<ControlMap>()
    private val bar=HorizontalScrollView(c)
    private var popup:View?=null
    private var binding=-1
    private var selected=0
    private var before:ControlMap?=null
    private fun checkpoint(){
        if(history.size>=60)history.removeFirst()
        history.addLast(m.copy());future.clear()
    }
    private fun redraw(){m.link();board.invalidate()}
    private fun travel(from:ArrayDeque<ControlMap>,to:ArrayDeque<ControlMap>){
        if(from.isEmpty())return
        to.addLast(m.copy());m.restore(from.removeLast());redraw()
    }
    init {
        addView(board,LayoutParams(MATCH,MATCH))
        board.onStartDrag={before=m.copy()}
        board.onPick={slot,moved->
            if(moved){
                before?.let{if(history.size>=60)history.removeFirst();history.addLast(it);future.clear()}
                redraw()
            }else settings(slot)
            before=null
        }
        val top=c.row().apply{
            setPadding(c.dp(4),c.dp(3),c.dp(4),c.dp(3))
            background=c.shape(0xf5151519.toInt(),18,BORDER)
            fun action(s:String,accent:Boolean=false,fn:()->Unit){
                put(c.btn(s,accent,fn).apply{textSize=13f;minHeight=0;setPadding(c.dp(9),0,c.dp(9),0)},WRAP,c.dp(37),gap=2)
            }
            action("Cancelar"){finishEdit(false)}
            action("+ Botão"){addChoices()}
            action("Desfazer"){travel(history,future)}
            action("Refazer"){travel(future,history)}
            action("↕"){
                val p=bar.layoutParams as LayoutParams
                p.gravity=Gravity.CENTER_HORIZONTAL or if(p.gravity and Gravity.VERTICAL_GRAVITY_MASK==Gravity.TOP)Gravity.BOTTOM else Gravity.TOP
                bar.layoutParams=p
            }
            action("Salvar",true){Profiles.save(c,profile,m);finishEdit(true)}
        }
        bar.addView(top)
        addView(bar,LayoutParams(WRAP,WRAP,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{
            topMargin=c.dp(8);bottomMargin=c.dp(8)
        })
        isFocusableInTouchMode=true
        requestFocus()
    }
    private fun dismiss(){
        popup?.let{removeView(it)};popup=null;binding=-1;redraw()
    }
    private fun open(title:String,content:LinearLayout.()->Unit){
        dismiss()
        val c=context
        val shield=FrameLayout(c).apply{
            setBackgroundColor(0x66000000)
            setOnClickListener{dismiss()}
        }
        val stack=c.column().apply {
            isClickable=true
            setPadding(c.dp(14),c.dp(10),c.dp(14),c.dp(16))
            val head=c.row()
            head.put(c.label(title,17,WHITE,true),0,WRAP,1f)
            head.put(c.btn("OK",true){dismiss()},WRAP,c.dp(38))
            put(head)
            content()
        }
        val sc=ScrollView(c).apply{background=c.shape(PANEL,17,BORDER);addView(stack)}
        shield.addView(sc,LayoutParams(minOf(c.dp(350),(width-c.dp(18)).coerceAtLeast(1)),WRAP,Gravity.CENTER).apply{
            topMargin=c.dp(7);bottomMargin=c.dp(7)
        })
        popup=shield;addView(shield,LayoutParams(MATCH,MATCH))
    }
    private fun addChoices(){
        val c=context
        open("Adicionar controle"){
            put(c.btn("Novo botão",true){add(-1)},gap=8)
            for(i in m.enabled.indices)if(!m.enabled[i] && (i<=ControlMap.QUICK||i==ControlMap.CAMERA)){
                put(c.btn("Restaurar "+Profiles.slot(i,m)){
                    checkpoint()
                    m.enabled[i]=true
                    if(i==ControlMap.CAMERA)m.fps=true
                    else for(k in if(i==0)0..3 else (i+3)..(i+3)){
                        val base=ControlMap().apply{if(m.xbox)xboxPreset()}.keys[k]
                        m.keys[k]=if(m.binding(base)<0)base else m.spare()
                    }
                    settings(i)
                },gap=6)
            }
            put(c.label("Arraste para mover. Toque em um círculo para mudar a tecla, o tamanho ou a função.",13,SILVER),gap=10)
        }
    }
    private fun add(source:Int){
        val trial=m.copy()
        val slot=trial.add(source)
        if(slot<0){context.hint("Você já usou todos os 17 botões extras.");return}
        checkpoint();m.restore(trial);settings(slot)
    }
    private fun settings(slot:Int){
        selected=slot
        val c=context
        open(Profiles.slot(slot,m)){
            fun bind(i:Int){
                val prefix=if(i<4)Profiles.actions[i] else if(i==8)"Ataque rápido" else "Tecla"
                put(c.btn(prefix+"   ·   "+Profiles.keyName(m.keys[i])){choose(i)},gap=6)
            }
            if(slot==0)for(i in 0..3)bind(i)
            else if(slot!=ControlMap.CAMERA){
                bind(slot+3)
                if(slot==1 && m.enabled[5])bind(8)
            }
            if(slot in 1 until ControlMap.CAMERA && slot!=5){
                put(c.btn("Função   ·   "+Profiles.types[m.kind[slot]]){
                    open("Tipo do controle"){
                        Profiles.types.forEachIndexed{i,v->
                            put(c.btn(v,i==m.kind[slot]){checkpoint();m.kind[slot]=i;settings(slot)},gap=6)
                        }
                    }
                },gap=7)
            }
            var changed=false
            fun mark(){if(!changed){checkpoint();changed=true}}
            if(slot!=5){
                val line=c.row()
                val position=c.label("",12,MINT,true)
                fun coordinates(){
                    position.text="Centro   "+(1000*m.x[slot]).roundToInt()/10f+"%   ×   "+(1000*m.y[slot]).roundToInt()/10f+"%"
                }
                fun nudge(arrow:String,dx:Int,dy:Int){
                    val b=c.btn(arrow){
                        mark()
                        val step=maxOf(1,c.dp(2))
                        m.x[slot]=(m.x[slot]+dx*step/board.width.coerceAtLeast(1).toFloat()).coerceIn(.005f,.995f)
                        m.y[slot]=(m.y[slot]+dy*step/board.height.coerceAtLeast(1).toFloat()).coerceIn(.005f,.995f)
                        coordinates()
                        redraw()
                    }
                    line.put(b,0,c.dp(37),1f,if(line.childCount==0)0 else 5)
                }
                nudge("←",-1,0);nudge("↑",0,-1);nudge("↓",0,1);nudge("→",1,0)
                coordinates();put(position,gap=10);put(line,gap=6)
                if(slot>0 && m.kind[slot] in intArrayOf(2,3,5)){
                    range("Sensibilidade",1,300,(m.gain[slot]*100).roundToInt()){mark();m.gain[slot]=it/100f}
                }
                range("Tamanho",40,200,(m.size[slot]*100).roundToInt()){mark();m.size[slot]=it/100f;redraw()}
                range("Opacidade",10,100,(m.opacity[slot]*100).roundToInt()){mark();m.opacity[slot]=it/100f;redraw()}
            }else put(c.label("Usa a posição do ataque principal.",13,SILVER),gap=8)
            if(slot==1 && m.enabled[5])put(c.btn("Desativar ataque rápido"){checkpoint();m.remove(5);settings(slot)},gap=6)
            val buttons=c.row()
            if(slot in 1 until ControlMap.CAMERA && slot!=5)buttons.put(c.btn("Duplicar"){add(slot)},0,WRAP,1f)
            buttons.put(c.btn("Excluir"){
                checkpoint();m.remove(slot)
                if(slot==1)m.remove(5)
                dismiss()
            }.apply{setTextColor(BLUSH)},0,WRAP,1f,5)
            put(buttons,gap=9)
        }
    }
    private fun choose(i:Int){
        val c=context
        open("Pressione a tecla"){
            put(c.label("Use Shift ou Ctrl junto com uma tecla, ou escolha um botão abaixo. Teclas repetidas trocam de lugar.",13,SILVER),gap=8)
            mouseChoices{applyKey(it)}
        }
        binding=i
    }
    private fun applyKey(key:Int){
        if(binding<0)return
        checkpoint();m.assign(binding,key);settings(selected)
    }
    fun handle(e:KeyEvent):Boolean {
        if(e.keyCode==KeyEvent.KEYCODE_BACK || e.keyCode==KeyEvent.KEYCODE_ESCAPE){
            if(popup==null)return false
            if(e.action==KeyEvent.ACTION_DOWN)dismiss()
            return true
        }
        if(binding<0)return false
        val k=Profiles.captureKey(e)
        if(k>0)applyKey(k)else if(k<0)context.hint("Tecla reservada.")
        return true
    }
    override fun dispatchKeyEvent(event:KeyEvent)=handle(event)||super.dispatchKeyEvent(event)
}

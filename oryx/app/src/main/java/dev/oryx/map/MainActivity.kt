package dev.oryx.map

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import rikka.shizuku.Shizuku
import java.util.Locale
import kotlin.math.*

class MainActivity:Activity() {
    private lateinit var name:String
    private lateinit var layout:ControlMap
    private var dialog:Dialog?=null
    private var scroll:ScrollView?=null
    private var binding=-1
    private val h=Handler(Looper.getMainLooper())
    private val grant=Shizuku.OnRequestPermissionResultListener { code,result ->
        if(code==17) runOnUiThread {
            if(result!=PackageManager.PERMISSION_GRANTED) hint("O acesso foi recusado. O teste local continua disponível.")
            render()
        }
    }
    private val received=Shizuku.OnBinderReceivedListener { h.post { if(!isFinishing && !isDestroyed) render() } }
    private val lost=Shizuku.OnBinderDeadListener { h.post { if(!isFinishing && !isDestroyed) render() } }

    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        name=state?.getString("profile")?:if(display?.displayId!=Display.DEFAULT_DISPLAY) Profiles.DEX else Profiles.selected(this)
        Profiles.select(this,name)
        Shizuku.addBinderReceivedListener(received)
        Shizuku.addBinderDeadListener(lost)
        Shizuku.addRequestPermissionResultListener(grant)
    }
    override fun onSaveInstanceState(state:Bundle) {
        state.putString("profile",name);super.onSaveInstanceState(state)
    }
    override fun onResume() {
        super.onResume()
        if(MapperService.current?.sessionActive()==true) MapperService.current?.end()
        render()
        h.postDelayed({ if(!isFinishing && !isDestroyed && hasWindowFocus() && dialog==null) render() },650)
    }
    override fun onPause(){h.removeCallbacksAndMessages(null);super.onPause()}
    override fun onDestroy() {
        dialog?.dismiss()
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(lost)
        Shizuku.removeRequestPermissionResultListener(grant)
        super.onDestroy()
    }

    private fun render() {
        layout=Profiles.read(this,name)
        val pos=scroll?.scrollY?:0
        val enabled=MapperService.allowed() && MapperService.current!=null
        val root=FrameLayout(this)
        insets(root)
        val wide=resources.configuration.screenWidthDp>=710 && resources.configuration.screenHeightDp>=420
        val page=column()
        page.setPadding(dp(18),dp(8),dp(18),dp(10))
        val sc=ScrollView(this).apply {
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isFillViewport=true
        }
        scroll=sc
        val maxWidth=dp(if(wide) 1040 else 580)
        val wrap=FrameLayout(this)
        wrap.addView(page,FrameLayout.LayoutParams(MATCH,WRAP))
        sc.addView(wrap,FrameLayout.LayoutParams(MATCH,WRAP))
        root.addView(sc,FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER_HORIZONTAL))
        root.addOnLayoutChangeListener { _,left,_,right,_,_,_,_,_ ->
            val limit=min(maxWidth,right-left-root.paddingLeft-root.paddingRight)
            if(limit>0 && sc.layoutParams.width!=limit) sc.layoutParams=sc.layoutParams.apply { width=limit }
        }
        val bar=row()
        val logo=ImageView(this).apply {setImageResource(R.drawable.ic_oryx); background=shape(PANEL,11);clipToOutline=true}
        bar.put(logo,dp(39),dp(39))
        bar.put(label("oryX",25,WHITE,true).apply { letterSpacing=-.05f },0,WRAP,1f,9)
        val access=label(if(enabled) "Conectado" else "Acessos",13,if(enabled) MINT else BLUSH,true)
        access.setPadding(dp(14),dp(11),dp(14),dp(11))
        access.tap(PANEL,20,BORDER){setup()}
        bar.put(access,WRAP,dp(44))
        page.put(bar,h=dp(54))
        val body=if(wide) row().apply{gravity=Gravity.TOP} else column()
        val preview=column()
        preview.put(label("Brawl Stars",29,WHITE,true).apply { letterSpacing=-.04f },gap=10)
        val tabs=row().apply{ background=shape(PANEL,16);setPadding(dp(4),dp(4),dp(4),dp(4)) }
        for(item in arrayOf(Profiles.PHONE,Profiles.DEX)) {
            val on=item==name
            val option=row().apply {
                gravity=Gravity.CENTER
                tap(if(on) 0xff342025.toInt() else Color.TRANSPARENT,12,if(on) 0xff63313a.toInt() else 0){
                    name=item; Profiles.select(this@MainActivity,name); render()
                }
                val tint=if(on) BLUSH else SILVER
                put(Glyph(this@MainActivity,if(item==Profiles.PHONE)"phone" else "dex",tint),dp(18),dp(18))
                put(label(if(item==Profiles.DEX) "Samsung DeX" else item,14,tint,true),WRAP,WRAP,gap=7)
                isSelected=on
            }
            tabs.put(option,0,dp(41),1f)
        }
        preview.put(tabs,gap=17)
        val editAction={ startActivity(Intent(this,BoardActivity::class.java).putExtra(BoardActivity.EDIT,true)) }
        val board=Board(this,layout,BoardMode.PREVIEW)
        board.isFocusable=true;board.setOnClickListener { editAction() }
        val box=FrameLayout(this).apply {
            background=shape(PANEL,18,BORDER);clipToOutline=true
            addView(board,FrameLayout.LayoutParams(MATCH,MATCH))
            val tag=label("Editar posições",12,WHITE,true).apply {
                gravity=Gravity.CENTER
                setPadding(dp(13),0,dp(13),0)
                tap(0xd929272f.toInt(),18,0x36ffffff){editAction()}
            }
            addView(tag,FrameLayout.LayoutParams(WRAP,dp(36),Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply{ topMargin=dp(10) })
            addOnLayoutChangeListener{ view,l,_,r,_,_,_,_,_ ->
                val ideal=((r-l)*.49f).roundToInt().coerceIn(dp(140),dp(260))
                if(view.layoutParams.height!=ideal) view.layoutParams=view.layoutParams.apply { height=ideal }
            }
        }
        preview.put(box,h=dp(177),gap=14)
        val actions=row()
        actions.put(btn("Testar"){testChoice()},0,dp(53),.78f)
        actions.put(btn(if(enabled) "Abrir Brawl Stars" else "Configurar acesso",true){
            if(MapperService.current!=null && MapperService.allowed()) launch(false) else setup()
        },0,dp(53),1.54f,10)
        preview.put(actions,gap=14)
        val controls=column()
        controls.put(label("Controles",19,WHITE,true),gap=if(wide) 20 else 24)
        val group=column().apply{background=shape(PANEL,17);setPadding(dp(4),dp(3),dp(4),dp(3))}
        fun setting(icon:String,title:String,desc:String,task:()->Unit) {
            if(group.childCount>0) group.put(View(this).apply {setBackgroundColor(BORDER)},h=1)
            val line=row().apply {
                setPadding(dp(12),dp(13),dp(7),dp(13))
                tap(PANEL,13,task=task)
                put(Glyph(this@MainActivity,icon,BLUSH),dp(22),dp(22))
                val content=column()
                content.put(label(title,16,WHITE,true))
                content.put(label(desc,13,SILVER),gap=4)
                put(content,0,WRAP,1f,13)
                put(Glyph(this@MainActivity,"arrow",SILVER),dp(19),dp(19))
            }
            group.put(line)
        }
        setting("keyboard","Teclas e mouse",(0..3).joinToString(" "){Profiles.keyName(layout.keys[it])}+"    ·    "+
            (4..7).joinToString("  "){Profiles.keyName(layout.keys[it])}){bindings()}
        setting("sliders","Mira e movimento",sens(layout.sensitivity)+"    ·    "+if(layout.drag)"Arrastar" else "Direção do cursor"){tuning()}
        setting("pulse","Latência",if(Stats.sent.snapshot()[0]>0) Stats.summary(Stats.sent) else "Ver medições do último teste"){latency()}
        controls.put(group,gap=12)
        val help=label("Como jogar e pausar",14,SILVER,true).apply{
            gravity=Gravity.CENTER
            tap(Color.BLACK,12){help()}
        }
        controls.put(help,h=dp(48),gap=6)
        if(wide) {body.put(preview,0,WRAP,1f);body.put(controls,0,WRAP,1f,26)}
        else {body.put(preview);body.put(controls)}
        page.put(body)
        setContentView(root)
        sc.post { sc.scrollTo(0,pos) }
    }

    private fun sheet(title:String,content:LinearLayout.(Dialog)->Unit) {
        dialog?.dismiss()
        binding=-1
        val d=Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val column=column().apply { setPadding(dp(20),dp(19),dp(20),dp(19)) }
        val top=row()
        top.put(label(title,22,WHITE,true),0,WRAP,1f)
        top.put(btn("×"){d.dismiss()}.apply{textSize=24f;contentDescription="Fechar"},dp(44),dp(44))
        column.put(top)
        column.gap(13)
        column.content(d)
        d.setContentView(ScrollView(this).apply{addView(column)})
        d.window?.apply {
            setBackgroundDrawable(shape(PANEL,23,BORDER))
            setDimAmount(.74f)
        }
        d.setOnDismissListener { if(dialog===d){ binding=-1;dialog=null } }
        d.setOnKeyListener { _,code,e ->
            if(binding<0 || code==KeyEvent.KEYCODE_BACK) false
            else {
                if(e.action==KeyEvent.ACTION_DOWN && e.repeatCount==0) {
                    if(code==KeyEvent.KEYCODE_ESCAPE) bindings()
                    else if(Profiles.assignable(code)) bind(code)
                    else hint("Tecla reservada. Escolha outra.")
                }
                true
            }
        }
        dialog=d
        d.show()
        val size=windowManager.currentWindowMetrics.bounds
        d.window?.setLayout(min(dp(500),size.width()-dp(28)),WRAP)
    }

    private fun LinearLayout.note(value:String) {
        put(label(value,14,SILVER).apply{setLineSpacing(dp(2).toFloat(),1.04f)},gap=6)
    }
    private fun setup()=sheet("Acessos do Android"){d->
        val ok=MapperService.allowed()
        val service=MapperService.current!=null
        put(label("Shizuku",17,if(ok) MINT else WHITE,true))
        note("Usa a depuração sem fio para enviar seus toques sem root. Inicie o Shizuku novamente após reiniciar o celular.")
        put(btn(if(ok) "Shizuku autorizado" else if(Shizuku.pingBinder()) "Autorizar oryX" else "Abrir Shizuku",!ok){
            d.dismiss()
            if(!Shizuku.pingBinder() || ok) {
                val i=packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?:
                    Intent(Intent.ACTION_VIEW,Uri.parse("https://shizuku.rikka.app/download/"))
                runCatching{startActivity(i)}.onFailure{hint("Instale o Shizuku pelo site oficial.")}
            } else runCatching {
                if(Shizuku.shouldShowRequestPermissionRationale()) hint("Em Shizuku, abra Aplicativos autorizados e selecione oryX.")
                else Shizuku.requestPermission(17)
            }.onFailure { hint("Reabra o Shizuku e tente novamente.") }
        },gap=10)
        put(label("Acessibilidade",17,if(service)MINT else WHITE,true),gap=22)
        note("Escolha oryX em Aplicativos instalados. O serviço identifica a janela ativa, mostra o editor e recebe comandos físicos. A permissão permite observar janelas. O app não salva textos, senhas ou imagens.")
        put(btn(if(service)"Gerenciar acessibilidade" else "Abrir acessibilidade",ok && !service){
            d.dismiss()
            runCatching{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}.onFailure { hint("Abra Acessibilidade nos Ajustes do Android.") }
        },gap=10)
        gap(10)
        note("O teste local funciona sem esses acessos. O oryX não pede permissão de internet.")
    }
    private fun testChoice()=sheet("Testar controles"){d->
        note("Confira o movimento, a direção e as teclas dentro do oryX, sem ativar serviços.")
        put(btn("Teste local",true){
            d.dismiss(); startActivity(Intent(this@MainActivity,BoardActivity::class.java))
        },gap=9)
        gap(12)
        note("No teste completo, o Shizuku envia toques para o próprio oryX. Ative com F8 ou use o painel. Segure W e o botão esquerdo, mova o mouse e solte apenas o botão.")
        put(btn("Teste completo"){
            d.dismiss(); launch(true)
        },gap=9)
    }
    private fun launch(lab:Boolean) {
        val service=MapperService.current
        if(service==null || !MapperService.allowed()) {setup();return}
        val intent=if(lab) Intent(this,BoardActivity::class.java).putExtra(BoardActivity.LIVE,true)
            else packageManager.getLaunchIntentForPackage(GAME)
        if(intent==null){hint("Brawl Stars não está instalado neste perfil.");return}
        if(lab) {
            // The lab controls its own lifecycle. Let the landscape activity
            // take focus first so the main screen cannot be mistaken for it.
            startActivity(intent)
            return
        }
        fun open(){
            hint("Aguarde o painel. F8 ativa ou pausa o mapeamento.")
            service.startSession(lab){
                if(!isFinishing && !isDestroyed && !isChangingConfigurations) {
                    startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display?.displayId?:0).toBundle())
                } else service.end()
            }
        }
        sheet("Antes de abrir o jogo"){d->
            note("Mapeadores externos podem contrariar as regras da Supercell e colocar sua conta em risco. A compatibilidade com o jogo não foi confirmada.")
            note("Com o controle ativo, o mouse fica reservado ao oryX. Pressione F8 para liberar o cursor e usar os menus.")
            put(btn("Abrir e manter pausado",true){ d.dismiss(); open() },gap=16)
            put(btn("Voltar"){d.dismiss()},gap=9)
        }
    }
    private fun help()=sheet("Como jogar"){_->
        note("Conecte o teclado e o mouse por USB ou Bluetooth. Abra o oryX na tela que vai usar e escolha Celular ou Samsung DeX. No monitor, maximize a janela do jogo.")
        note("Abra o teste completo primeiro. Use Ajustar para arrastar os círculos até o centro dos botões reais. Salve e use Ativar. Cada perfil guarda suas próprias posições.")
        note("Na mira por cursor, aponte a partir do centro da tela. Segure o botão para mirar e solte para disparar. No modo Arrastar, o ponto de partida é onde você clicou.")
        note("F8 ativa ou pausa. F9 abre ou fecha o editor. Esc encerra o mapeamento. Pause antes de usar o chat, trocar de tela ou navegar nos menus.")
        note("Se o mouse estiver reservado, use o teclado ou toque na tela. Sair fecha o painel. Ao sair da janela, a sessão é encerrada.")
    }
    private fun bind(code:Int) {
        if(binding<0) return
        layout.assign(binding,code)
        Profiles.save(this,name,layout)
        binding=-1
        render()
        bindings()
    }
    private fun bindings() {
        sheet("Teclas e mouse"){d->
            note("Escolha uma ação e pressione uma tecla. Se ela estiver em uso, as duas trocam de lugar.")
            Profiles.actions.forEachIndexed { i,s ->
                val line=row()
                line.put(label(s,15),0,WRAP,1f)
                line.put(btn(Profiles.keyName(layout.keys[i])){
                    sheet(s){_->
                        note("Pressione uma tecla ou escolha um botão do mouse. Esc cancela.")
                        val choices=row()
                        for(k in intArrayOf(-1,-2,-4,-8,-16)) choices.put(btn(Profiles.keyName(k)){bind(k)}.apply { setPadding(0,0,0,0) },0,dp(45),1f,if(k==-1)0 else 5)
                        put(choices,gap=13)
                        note("M1 esquerdo  ·  M2 direito  ·  M3 roda  ·  M4/M5 laterais")
                    }
                    binding=i
                },dp(114),dp(44))
                put(line,gap=8)
            }
            put(btn("Restaurar teclas"){
                ControlMap().keys.copyInto(layout.keys)
                Profiles.save(this@MainActivity,name,layout);d.dismiss();render()
            },gap=16)
        }
    }
    private fun sens(v:Float)=String.format(Locale.forLanguageTag("pt-BR"),"%.2f×",v)
    private fun tuning()=sheet("Mira e movimento"){d->
        val m=layout.copy()
        val mode=btn(""){}
        fun redraw(){ mode.text=if(m.drag)"Mira • Arrastar" else "Mira • Direção do cursor" }
        redraw()
        mode.setOnClickListener{m.drag=!m.drag;redraw()}
        put(mode)
        note("Toque para alternar entre mirar a partir do centro da tela ou arrastar a partir do clique.")
        fun slider(s:String,min:Int,max:Int,value:Int,fmt:(Int)->String,applyValue:(Int)->Unit) {
            val line=row()
            val result=label(fmt(value),14,BLUSH,true)
            line.put(label(s,15),0,WRAP,1f)
            line.put(result,WRAP,WRAP)
            put(line,gap=18)
            val seek=SeekBar(this@MainActivity)
            seek.min=min;seek.max=max;seek.progress=value
            seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onStartTrackingTouch(s:SeekBar){}
                override fun onStopTrackingTouch(s:SeekBar){}
                override fun onProgressChanged(s:SeekBar,p:Int,user:Boolean){ result.text=fmt(p);applyValue(p) }
            })
            put(seek,h=dp(41))
        }
        slider("Sensibilidade",25,300,(m.sensitivity*100).roundToInt(),{sens(it/100f)}){ m.sensitivity=it/100f }
        val percent={ v:Int -> String.format(Locale.forLanguageTag("pt-BR"),"%.1f%%",v/10f) }
        slider("Raio de movimento",35,200,(m.walkRadius*1000).roundToInt(),percent){m.walkRadius=it/1000f}
        slider("Raio da mira",35,200,(m.aimRadius*1000).roundToInt(),percent){m.aimRadius=it/1000f}
        note("Os raios usam o lado menor da janela como referência.")
        put(btn("Salvar em $name",true){Profiles.save(this@MainActivity,name,m);d.dismiss();render()},gap=12)
        put(btn("Restaurar ajustes"){
            val original=ControlMap()
            m.walkRadius=original.walkRadius;m.aimRadius=original.aimRadius;m.sensitivity=1f;m.drag=false
            Profiles.save(this@MainActivity,name,m);d.dismiss();render()
        },gap=8)
    }
    private fun latency()=sheet("Latência"){d->
        put(label("Entrada até o oryX",16,WHITE,true))
        note(Stats.summary(Stats.system))
        put(label("Processamento do oryX",16,WHITE,true),gap=15)
        note(Stats.summary(Stats.engine))
        note("Da entrada no mapeador ao retorno do envio pelo Shizuku, incluindo a fila interna.")
        put(label("Total até o envio",16,WHITE,true),gap=15)
        note(Stats.summary(Stats.sent))
        note("Desde o evento no Android. O sistema ainda pode estar entregando o toque.")
        put(label("Recebimento no teste",16,WHITE,true),gap=17)
        note(Stats.summary(Stats.received))
        note("Tempo até o toque chegar à tela de teste do oryX. Não mede o tempo do periférico, a imagem na tela ou o ping do jogo.")
        note("Últimas 256 amostras. P95 é o tempo que 95% delas não ultrapassaram.")
        put(btn("Iniciar teste completo",true){d.dismiss();launch(true)},gap=17)
    }
}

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
        MapperService.current?.recheck()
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
        bar.put(label("oryX",25,WHITE,true).apply { letterSpacing=-.05f },WRAP,WRAP,gap=9)
        bar.put(label("0.2.7",12,BLUSH,true),0,WRAP,1f,8)
        val access=label(if(enabled) "Conectado" else "Acessos",13,if(enabled) MINT else BLUSH,true)
        access.setPadding(dp(14),dp(11),dp(14),dp(11))
        access.tap(PANEL,20,BORDER){setup()}
        bar.put(access,WRAP,dp(44))
        page.put(bar,h=dp(54))
        val nav=column()
        var rail=row()
        nav.put(rail)
        fun tab(text:String,action:()->Unit){
            val current=text=="Início"
            rail.put(label(text,13,if(current) BLUSH else SILVER,true).apply{
                gravity=Gravity.CENTER
                maxLines=1
                setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP)
                tap(if(current)0xff351922.toInt() else PANEL,12,task=action)
            },0,dp(35),1f,gap=if(rail.childCount==0)0 else 4)
        }
        tab("Início"){sc.smoothScrollTo(0,0)}
        tab("Meus jogos"){games()}
        tab("Mapeamento"){bindings()}
        if(resources.configuration.screenWidthDp<705){rail=row();nav.put(rail,gap=4)}
        tab("Mouse"){tuning()}
        tab("Desempenho"){latency()}
        tab("Configurações"){settings()}
        page.put(nav,gap=10)
        val body=if(wide) row().apply{gravity=Gravity.TOP} else column()
        val preview=column()
        val gameRow=row()
        gameRow.put(label(Profiles.title(this),25,WHITE,true).apply {
            letterSpacing=-.04f
            maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END;tap(Color.BLACK,12){games()}
        },0,WRAP,1f)
        gameRow.put(btn(Profiles.active(this,name)+"  ▾"){variants()}.apply{
            textSize=13f;this.maxWidth=dp(145);maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
        },WRAP,dp(36),gap=5)
        preview.put(gameRow,gap=14)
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
        preview.put(tabs,gap=11)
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
                val ideal=((r-l)*.49f).roundToInt().coerceIn(dp(135),dp(224))
                if(view.layoutParams.height!=ideal) view.layoutParams=view.layoutParams.apply { height=ideal }
            }
        }
        preview.put(box,h=dp(177),gap=14)
        if(MapperService.current?.sessionActive()==true){
            val sessionActions=row()
            sessionActions.put(btn("Procurar painel"){MapperService.current?.retryPanel()},0,dp(45),1.18f)
            sessionActions.put(btn("Encerrar sessão"){
                MapperService.current?.end()
                render()
            },0,dp(45),1f,8)
            preview.put(sessionActions,gap=10)
        }
        val actions=row()
        actions.put(btn("Testar"){testChoice()},0,dp(53),.78f)
        actions.put(btn(if(enabled) "Abrir jogo" else "Configurar acesso",true){
            if(MapperService.current!=null && MapperService.allowed()) launch(false) else setup()
        },0,dp(53),1.54f,10)
        preview.put(actions,gap=14)
        val controls=column()
        val section=row()
        section.put(label("Controles",18,WHITE,true),0,WRAP,1f)
        section.put(btn(modelName(layout)+"  ▾"){models()}.apply{
            textSize=13f;minHeight=0;setTextColor(BLUSH)
        },WRAP,dp(34))
        controls.put(section,gap=18)
        val group=column().apply{background=shape(PANEL,17);setPadding(dp(4),dp(3),dp(4),dp(3))}
        fun setting(icon:String,title:String,desc:String,task:()->Unit) {
            if(group.childCount>0) group.put(View(this).apply {setBackgroundColor(BORDER)},h=1)
            val line=row().apply {
                setPadding(dp(12),dp(10),dp(7),dp(10))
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
        setting("keyboard","Teclas e mouse","F8 ativa   ·   F9 edita   ·   Esc encerra"){bindings()}
        setting("sliders","Mira e movimento",sens(layout.sensitivity)+"    ·    "+if(layout.capture)"Captura do mouse" else "Cursor visível"){tuning()}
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
                if(code==KeyEvent.KEYCODE_ESCAPE)bindings()
                else {
                    val k=Profiles.captureKey(e)
                    if(k>0)bind(k)else if(k<0)hint("Tecla reservada. Escolha outra.")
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
        note("Se tiver uma instalação antiga separada, desative o serviço dela. Escolha oryX 0.2.7 • Controles em Aplicativos instalados. O serviço identifica a janela ativa, mostra o editor e recebe comandos físicos. A permissão permite observar janelas. O app não salva textos, senhas ou imagens.")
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
    private fun attachOpen(){
        val service=MapperService.current
        if(service==null || !MapperService.allowed()){setup();return}
        if(service.sessionActive())service.retryPanel()
        else{
            service.startSession(false,display?.displayId?:0){}
            if(service.sessionActive())hint("Clique na janela de "+Profiles.title(this)+".")
        }
        render()
    }
    private fun launch(lab:Boolean) {
        val service=MapperService.current
        if(service==null || !MapperService.allowed()) {setup();return}
        if(service.sessionActive()){
            hint("Encerre a sessão anterior antes de iniciar outra.")
            return
        }
        val pkg=Profiles.game(this)
        val intent=if(lab) Intent(this,BoardActivity::class.java).putExtra(BoardActivity.LIVE,true)
            else if(Profiles.cloud(this)) Intent(Intent.ACTION_VIEW,Uri.parse("https://www.xbox.com/play")).setPackage(pkg)
            else packageManager.getLaunchIntentForPackage(pkg)
        if(intent==null || !lab && !Profiles.eligible(this,pkg)){hint("Jogo indisponível. Confira Meus jogos.");return}
        if(lab) {
            // The lab controls its own lifecycle. Let the landscape activity
            // take focus first so the main screen cannot be mistaken for it.
            startActivity(intent)
            return
        }
        fun open(){
            hint("Aguarde o painel. F8 ativa ou pausa o mapeamento.")
            val current=MapperService.current
            if(current==null){setup();return}
            current.startSession(lab,display?.displayId?:0){
                if(!isFinishing && !isDestroyed && !isChangingConfigurations) {
                    runCatching {
                        startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(display?.displayId?:0).toBundle())
                    }.getOrElse { startActivity(intent) }
                } else current.end()
            }
        }
        sheet("Antes de abrir o jogo"){d->
            note(Profiles.title(this@MainActivity)+"   ·   "+pkg)
            note("Confirme que escolheu o app correto. Use só em jogos que permitem mapeadores. O uso pode levar a punições, inclusive no Brawl Stars.")
            if(pkg in Profiles.browsers || Profiles.cloud(this@MainActivity))note("O perfil abrange o navegador inteiro. Entre na conta com o mapeamento pausado. Ative só dentro do jogo com controles de toque e encerre antes de trocar de aba.")
            if(layout.invisible)note("Modo invisível. Você precisa do teclado para pausar com F8 ou encerrar com Esc.")
            if(layout.xbox)note("Clique esquerdo ou Z para RT. Clique direito ou V para LT. F10 alterna entre clique livre e controle.")
            note("Com o controle ativo, o mouse fica reservado ao oryX. Pressione F8 para liberar o cursor e usar os menus.")
            put(btn("Abrir e manter pausado",true){ d.dismiss(); open() },gap=16)
            put(btn("Usar janela aberta"){d.dismiss();attachOpen()},gap=9)
            put(btn("Voltar"){d.dismiss()},gap=9)
        }
    }
    private fun modelName(m:ControlMap)=when{
        m.xbox->"Xbox"
        m.fps->"FPS"
        else->"MOBA"
    }
    private fun selectModel(label:String){
        val matches=Profiles.variants(this,name).firstOrNull{
            it==label && modelName(Profiles.readVariant(this,name,it))==label
        }
        if(matches!=null){
            Profiles.switch(this,name,matches)
            render()
        }else{
            val m=ControlMap()
            when(label){
                "Xbox"->m.xboxPreset()
                "FPS"->m.fpsPreset()
            }
            createNamed(label,m)
        }
    }
    private fun models()=sheet("Modo de controle"){d->
        note("Escolha um perfil para "+Profiles.title(this@MainActivity)+". Suas posições atuais ficam salvas no perfil anterior.")
        fun model(id:String,title:String,desc:String){
            put(btn(title,id==modelName(layout)){d.dismiss();selectModel(id)},gap=12)
            note(desc)
        }
        model("Xbox","Controle Xbox · xCloud","Para botões de toque visíveis. M1 ou Z aciona RT e M2 ou V aciona LT. Use F9 para alinhar os círculos.")
        model("FPS","FPS · Câmera livre","Mouse para olhar, M1 e M2 para segurar os botões na tela.")
        model("MOBA","MOBA · Mira direcional","Mire o ataque e o Super com o mouse. Segure Q para arrastar o acessório.")
        put(btn("Meus perfis"){variants()},gap=12)
    }
    private fun help()=sheet("Como jogar"){_->
        note("Conecte o teclado e o mouse por USB ou Bluetooth. Abra o oryX na tela que vai usar e escolha Celular ou Samsung DeX. No monitor, maximize a janela do jogo.")
        note("Abra o teste completo primeiro. Use Ajustar para arrastar os círculos até o centro dos botões reais. Salve e use Ativar. Cada perfil guarda suas próprias posições.")
        note("Na mira por cursor, aponte a partir do centro da tela. Segure o botão para mirar e solte para disparar. No modo Arrastar, o ponto de partida é onde você clicou.")
        note("F8 ativa ou pausa. F9 abre ou fecha o editor. Esc encerra o mapeamento. Pause antes de usar o chat, trocar de tela ou navegar nos menus.")
        note("F10 alterna entre Jogar e Cursor. Em Cursor, clique ou arraste com M1 na ponta da seta. Se F10 já tiver outra função, use o botão Cursor no painel.")
        note("No Xbox, alinhe M1 a RT e M2 a LT com F9. Z e V também acionam os gatilhos quando estiverem livres. A posição do controle virtual varia conforme a janela.")
        note("F6 recolhe o painel. F7 troca o perfil de personagem e pausa. No editor, toque em um círculo para configurar a tecla, o tipo e o tamanho. Use + Botão para criar ou restaurar controles.")
        note("Para mirar um acessório, segure Q e mova o mouse. Solte para usar. Espaço toca no ataque. A alternância mantém um toque até a próxima pressão.")
        note("Se o aplicativo pausar ao capturar o mouse, use Esc e desative Captura no menu Mouse. A velocidade da rede e do jogo é independente do mapeamento.")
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
            if(layout.xbox){
                note("As letras à esquerda são do controle virtual. Alinhe os dois analógicos e os botões com F9.")
                choice("Z para RT e V para LT",layout.altTriggers){layout.altTriggers=it;persist()}
                note("Se Z ou V já estiver em uso, a função escolhida por você tem prioridade.")
            }
            for(i in layout.keys.indices){
                if(!layout.present(i))continue
                val title=if(i<4)Profiles.actions[i] else Profiles.slot(i-3,layout)
                val line=row()
                line.put(label(title,15),0,WRAP,1f)
                line.put(btn(Profiles.keyName(layout.keys[i])){
                    sheet(title){_->
                        note("Pressione uma tecla ou combine com Shift ou Ctrl. Esc cancela.")
                        mouseChoices{bind(it)}
                        note("M1 esquerdo  ·  M2 direito  ·  M3 roda  ·  M4/M5 laterais")
                    }
                    binding=i
                },dp(128),dp(43))
                put(line,gap=6)
            }
            put(btn("Adicionar ou editar botões",true){
                d.dismiss();startActivity(Intent(this@MainActivity,BoardActivity::class.java).putExtra(BoardActivity.EDIT,true))
            },gap=16)
            put(btn("Restaurar teclas"){
                val defaults=ControlMap().apply{if(layout.xbox)xboxPreset() else if(layout.fps)fpsPreset()}
                layout.keys.fill(0)
                for(i in layout.keys.indices)if(layout.present(i)){
                    val k=defaults.keys[i]
                    layout.keys[i]=if(k!=0 && layout.binding(k)<0)k else layout.spare()
                }
                Profiles.save(this@MainActivity,name,layout);d.dismiss();render()
            },gap=8)
        }
    }
    private fun sens(v:Float)=String.format(Locale.forLanguageTag("pt-BR"),"%.2f×",v)
    private fun tuning()=sheet("Mouse e sensibilidade"){d->
        val m=layout.copy()
        fun save(){if(!isDestroyed && !isFinishing){Profiles.save(this@MainActivity,name,m);render()}}
        put(btn("Modo de controle   ·   "+modelName(m)+"  ▾",true){d.dismiss();models()})
        note("F10 alterna entre jogar e clicar na posição da seta. F8 pausa e libera o mouse do sistema.")
        val preview=CursorPreview(this@MainActivity,m)
        put(preview,h=dp(72),gap=12)
        val options=row()
        val style=btn(CursorArt.shapes[m.cursorStyle]){}
        fun next(){
            m.cursorStyle=(m.cursorStyle+1)%CursorArt.shapes.size
            style.text=CursorArt.shapes[m.cursorStyle]
            preview.invalidate()
        }
        style.setOnClickListener{next()}
        preview.setOnClickListener{next()}
        options.put(style,0,dp(40),1f)
        val tone=btn(CursorArt.names[m.cursorColor]){}
        tone.setOnClickListener{
            m.cursorColor=(m.cursorColor+1)%CursorArt.names.size
            tone.text=CursorArt.names[m.cursorColor]
            tone.setTextColor(CursorArt.ink(m.cursorColor))
            preview.invalidate()
        }
        tone.setTextColor(CursorArt.ink(m.cursorColor))
        options.put(tone,0,dp(40),1f,8)
        put(options,gap=6)
        range("Tamanho do cursor",12,48,m.cursorSize," dp"){m.cursorSize=it;preview.invalidate()}
        range("Velocidade do cursor",10,300,(m.cursorSpeed*100).roundToInt()){m.cursorSpeed=it/100f}
        choice("Iniciar com o cursor livre",m.startCursor){m.startCursor=it;save()}
        note("O cursor personalizado aparece no modo Cursor com captura. Toque na amostra para trocar o desenho.")
        choice("Captura ao ativar F8",m.capture){m.capture=it;save()}
        note("Com captura, o cursor some e o movimento é relativo. Se o jogo perder o foco, desligue esta opção.")
        range("Duração mínima do toque",0,90,m.minTouchMs," ms"){m.minTouchMs=it}
        note("Ajuda a reconhecer cliques rápidos. Só adia a soltura de toques curtos. Zero desliga o ajuste.")
        choice("Arrastar a partir do clique",m.drag){m.drag=it;save()}
        choice("Inverter eixo Y",m.invert){m.invert=it;save()}
        choice("Aceleração adicional",m.accelerate){m.accelerate=it;save()}
        range("Sensibilidade geral",1,300,(m.sensitivity*100).roundToInt()){m.sensitivity=it/100f}
        range("Horizontal",1,300,(m.horizontal*100).roundToInt()){m.horizontal=it/100f}
        range("Vertical",1,300,(m.vertical*100).roundToInt()){m.vertical=it/100f}
        range("Suavização",0,100,(m.smooth*100).roundToInt()){m.smooth=it/100f}
        range("Zona morta da mira",0,15,(m.dead*100).roundToInt()){m.dead=it/100f}
        range("Raio de movimento",35,200,(m.walkRadius*1000).roundToInt(),"‰"){m.walkRadius=it/1000f}
        range(if(m.xbox)"Raio do analógico direito" else "Raio da mira",35,200,(m.aimRadius*1000).roundToInt(),"‰"){m.aimRadius=it/1000f}
        choice("Mira no centro",m.reticle){m.reticle=it;save()}
        range("Tamanho da mira",4,32,m.crossSize," dp"){m.crossSize=it}
        val colors=listOf("Verde","Branco","Rosa")
        val color=btn("Mira   ·   "+colors[m.crossColor]){}
        color.setOnClickListener{
            m.crossColor=(m.crossColor+1)%colors.size;color.text="Mira   ·   "+colors[m.crossColor];save()
        }
        put(color,gap=8)
        note("Ajuste cada botão no F9. Um raio de 100‰ equivale a 10% do lado menor da janela. As alterações são salvas ao fechar.")
        put(btn("Concluir",true){d.dismiss()},gap=10)

        // Persist slider changes on exit, including the top close button.
        d.setOnShowListener{d.setOnDismissListener{save();if(dialog===d)dialog=null}}
    }
    private fun latency():Unit=sheet("Latência"){d->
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
        choice("Desempenho máximo",layout.fast){layout.fast=it;persist()}
        note("Agrupa o toque inicial e o primeiro deslocamento no mesmo envio e solicita a maior taxa de tela disponível. Pode gastar mais bateria.")
        choice("Medidor ao vivo",layout.telemetry){layout.telemetry=it;persist()}
        val prefs=getSharedPreferences("bench",MODE_PRIVATE)
        val previous=prefs.getString("last",null)
        if(previous!=null)note("Referência salva\n"+previous)
        put(btn("Salvar como referência"){
            if(Stats.received.snapshot()[0]==0L)hint("Faça o teste completo primeiro.")
            else {
                prefs.edit().putString("last",Stats.label+"\n"+Stats.summary(Stats.received)).apply()
                latency()
            }
        },gap=10)
        put(btn("Iniciar teste completo",true){d.dismiss();launch(true)},gap=11)
    }
    private fun persist(){
        Profiles.save(this,name,layout);render()
    }
    private fun games(){
        val c=this
        sheet("Meus jogos"){d->
            note("Escolha o app que receberá os toques. Cada jogo tem perfis separados no celular e no DeX.")
            for(pkg in Profiles.games(c)){
                put(btn(Profiles.title(c,pkg),pkg==Profiles.game(c)){
                    Profiles.choose(c,pkg);d.dismiss();render()
                },gap=8)
                put(label(pkg,12,SILVER),gap=5)
            }
            put(btn("+ Adicionar jogo"){picker(false)},gap=13)
            put(btn("Google Chrome · usar aba aberta"){
                val chrome="com.android.chrome"
                val service=MapperService.current
                when {
                    !Profiles.eligible(c,chrome)->hint("Chrome indisponível neste perfil Android.")
                    service==null || !MapperService.allowed()->{d.dismiss();setup()}
                    service.sessionActive()->hint("Encerre a sessão anterior primeiro.")
                    else->{
                        if(chrome in Profiles.games(c))Profiles.choose(c,chrome)
                        else Profiles.addGame(c,chrome,"Chrome",false)
                        d.dismiss()
                        render()
                        sheet("Vincular ao Chrome"){
                            confirm->
                            note("Deixe o jogo aberto no Chrome. Depois de vincular, clique na janela do Chrome no celular ou no monitor. O painel começa pausado. F8 libera o mouse para os menus. Encerre antes de trocar de aba ou digitar dados pessoais.")
                            put(btn("Vincular com Xbox",true){
                                confirm.dismiss()
                                selectModel("Xbox")
                                attachOpen()
                            },gap=12)
                            note("Use com os botões de toque do Xbox visíveis. F9 ajusta as posições. F10 abre o cursor para os menus.")
                            put(btn("Vincular e aguardar"){
                                confirm.dismiss()
                                attachOpen()
                            },gap=12)
                        }
                    }
                }
            },gap=8)
            put(btn("Xbox Cloud Gaming"){picker(true)},gap=8)
            put(btn("Perfis de personagem"){variants()},gap=8)
            val pkg=Profiles.game(c)
            if(pkg!=GAME)put(btn("Remover jogo selecionado"){
                sheet("Remover jogo?"){confirm->
                    note("Isso apaga os perfis de "+Profiles.title(c,pkg)+" nas duas telas do oryX.")
                    put(btn("Remover"){Profiles.removeGame(c,pkg);confirm.dismiss();render()},gap=12)
                }
            },gap=8)
        }
    }
    private var installed:List<Pair<String,String>>?=null
    private fun picker(cloud:Boolean){
        val c=this
        sheet(if(cloud)"Navegador para xCloud" else "Adicionar jogo"){d->
            note(if(cloud)"O atalho abre xbox.com/play. Use apenas jogos com controles virtuais ajustáveis. O oryX não emula um gamepad."
                else "Escolha um jogo com ícone no Android. Apps do sistema e perfis compartilhados podem ficar de fora. Confira o pacote antes de ativar.")
            val input=EditText(c).apply{hint="Pesquisar";isSingleLine=true}
            put(input,gap=7)
            val list=column()
            put(list,gap=9)
            fun refresh(){
                list.removeAllViews()
                val q=input.text.toString().trim()
                val items=installed
                if(items==null){list.put(label("Buscando apps…",14,SILVER));return}
                val result=items.filter{(pkg,title)->(!cloud||pkg in Profiles.browsers) && (title.contains(q,true)||pkg.contains(q,true))}
                if(result.isEmpty())list.put(label("Nenhum app compatível.",14,SILVER))
                for((pkg,title) in result){
                    list.put(btn(title+"\n"+pkg){
                        runCatching{Profiles.addGame(c,pkg,title,cloud)}.onSuccess{
                            d.dismiss();render()
                        }.onFailure{hint("Esse aplicativo não está disponível.")}
                    }.apply{textSize=13f},gap=6)
                }
            }
            input.addTextChangedListener(object:android.text.TextWatcher{
                override fun afterTextChanged(s:android.text.Editable?){refresh()}
                override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
            })
            installed=null;refresh()
            Thread{
                val apps=runCatching{Profiles.installed(applicationContext)}.getOrDefault(emptyList())
                runOnUiThread{if(!isDestroyed && dialog===d){installed=apps;refresh()}}
            }.start()
        }
    }
    private fun variants(){
        val c=this
        sheet("Perfis de personagem"){d->
            note(Profiles.title(c)+"   ·   "+name+"   ·   F7 troca e pausa")
            for(v in Profiles.variants(c,name)){
                put(btn(v,Profiles.active(c,name)==v){
                    Profiles.switch(c,name,v);d.dismiss();render()
                },gap=7)
            }
            val input=EditText(c).apply{hint="Nome do perfil";isSingleLine=true;maxLines=1}
            put(input,gap=11)
            put(btn("Criar cópia do atual"){
                runCatching{Profiles.create(c,name,input.text.toString().trim(),layout)}
                    .onSuccess{d.dismiss();render()}.onFailure{hint("Use um nome único de 1 a 30 caracteres.")}
            },gap=7)
            if(Profiles.active(c,name)!=Profiles.DEFAULT)put(btn("Excluir perfil ativo"){
                sheet("Excluir perfil?"){confirm->
                    note(Profiles.active(c,name))
                    put(btn("Excluir"){Profiles.delete(c,name);confirm.dismiss();render()},gap=10)
                }
            },gap=7)
        }
    }
    @Suppress("DEPRECATION")
    private fun settings(){
        val c=this
        sheet("Configurações"){d->
            note(Profiles.title(c)+"   ·   "+name+"   ·   "+Profiles.active(c,name))
            choice("Modo invisível",layout.invisible){layout.invisible=it;persist()}
            note("Oculta painel, mira e indicadores após a ativação. F8 pausa e Esc encerra.")
            choice("Exibir tecla pressionada",layout.showKeys){layout.showKeys=it;persist()}
            choice("Medidor ao vivo",layout.telemetry){layout.telemetry=it;persist()}
            put(btn("Perfis de personagem"){variants()},gap=12)
            put(btn("Exportar perfil JSON"){
                val i=Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                    addCategory(Intent.CATEGORY_OPENABLE);type="application/json"
                    putExtra(Intent.EXTRA_TITLE,"oryX-"+Profiles.active(c,name)+".json")
                }
                runCatching{startActivityForResult(i,25)}.onFailure{hint("Nenhum seletor de arquivo disponível.")}
            },gap=7)
            put(btn("Importar como novo perfil"){
                val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="*/*"}
                runCatching{startActivityForResult(i,26)}.onFailure{hint("Nenhum seletor disponível.")}
            },gap=7)
            put(btn("Criar perfil FPS"){
                createNamed("FPS",ControlMap().apply{fpsPreset()});d.dismiss()
            },gap=7)
            put(btn("Criar perfil Xbox"){
                createNamed("Xbox",ControlMap().apply{xboxPreset()});d.dismiss()
            },gap=7)
            put(btn("Criar perfil MOBA"){
                createNamed("MOBA",ControlMap());d.dismiss()
            },gap=7)
            put(btn("Acessos do Android"){setup()},gap=7)
            put(btn("Ajuda e atalhos"){help()},gap=7)
            note("oryX 0.2.7 beta  ·  Android 14+\nConfigurações locais. Sem acesso à internet.")
        }
    }
    private fun createNamed(prefix:String,m:ControlMap){
        val names=Profiles.variants(this,name)
        var i=1;var v=prefix
        while(v in names){i++;v="$prefix $i"}
        Profiles.create(this,name,v,m)
        render()
        hint("Perfil $v criado.")
    }
    @Deprecated("Android activity result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK || requestCode !in 25..26)return
        val uri=data?.data?:return
        if(uri.scheme!="content")return
        val raw=Profiles.encode(Profiles.read(this,name))
        val screen=name;val game=Profiles.game(this)
        Thread{
            val result=runCatching{
                if(requestCode==25){
                    checkNotNull(contentResolver.openOutputStream(uri,"wt")).use{it.write(raw.toByteArray())}
                    null
                }else{
                    val bytes=checkNotNull(contentResolver.openInputStream(uri)).use{it.readNBytes(65537)}
                    require(bytes.size<=65536)
                    Profiles.decode(bytes.toString(Charsets.UTF_8))
                }
            }
            runOnUiThread{
                if(!isDestroyed && !isFinishing){
                    result.onSuccess{m->
                        if(m==null)hint("Perfil exportado.")
                        else if(screen==name && game==Profiles.game(this)){
                            dialog?.dismiss();createNamed("Importado",m)
                        }else hint("Perfil alterado. Importe o arquivo novamente.")
                    }.onFailure{hint("Arquivo inválido ou indisponível. Verifique o formato e o limite de 64 KB.")}
                }
            }
        }.start()
    }
}

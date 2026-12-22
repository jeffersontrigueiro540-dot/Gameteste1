package dev.oryx.map

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.view.KeyEvent
import android.view.MotionEvent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object Profiles {
    const val PHONE="Celular"
    const val DEX="DeX"
    const val DEFAULT="Padrão"
    val actions=arrayOf("Avançar","Esquerda","Recuar","Direita")
    val types=arrayOf("Segurar","Toque","Mira direcional","Arrastar","Alternância","Câmera ao segurar")
    val buttons=intArrayOf(-1,-2,-4,-8,-16,-32,-64)
    private val xboxNames=arrayOf("Analógico E","RT","LT","LB","RB","Ataque rápido","A","X","B","Y","L3","R3","↑","↓","←","→")
    fun slot(i:Int,map:ControlMap):String {
        if(map.xbox && i==ControlMap.CAMERA)return "Analógico D"
        if(map.xbox && i in xboxNames.indices)return xboxNames[i]
        return slot(i,map.fps)
    }
    fun slot(i:Int,fps:Boolean=false)=when(i) {
        0->"Movimento"
        1->"Ataque"
        2->if(fps)"Mira" else "Super"
        3->if(fps)"Ação Q" else "Acessório"
        4->if(fps)"Ação E" else "Hipercarga"
        5->"Ataque rápido"
        ControlMap.CAMERA->"Câmera"
        else->"Botão "+(i-5)
    }
    fun keyName(code:Int):String=when(code) {
        0 -> "Definir"
        -1 -> "M1"
        -2 -> "M2"
        -4 -> "M3"
        -8 -> "M4"
        -16 -> "M5"
        -32 -> "Roda ↑"
        -64 -> "Roda ↓"
        KeyEvent.KEYCODE_SPACE -> "Espaço"
        KeyEvent.KEYCODE_SHIFT_LEFT -> "Shift E"
        KeyEvent.KEYCODE_SHIFT_RIGHT -> "Shift D"
        KeyEvent.KEYCODE_CTRL_LEFT -> "Ctrl E"
        KeyEvent.KEYCODE_CTRL_RIGHT -> "Ctrl D"
        in 1000..3999 -> arrayOf("","Shift+","Ctrl+","Ctrl+Shift+")[code/1000]+keyName(code%1000)
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace("DPAD_","").replace('_',' ')
    }
    fun mods(e:KeyEvent)=(if(e.isShiftPressed)1000 else 0)+(if(e.isCtrlPressed)2000 else 0)
    fun assignable(code:Int):Boolean {
        if(code<0)return code in buttons
        if(code>3999)return false
        val k=code%1000
        return k in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z || k in 7..16 || k in 19..22 ||
            k in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F5 || k in KeyEvent.KEYCODE_F10..KeyEvent.KEYCODE_F12 ||
            k in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 ||
            k in intArrayOf(62,66,55,56,69,70,76,68,71,72,73,74,75,61,67) ||
            code in intArrayOf(59,60,113,114)
    }
    fun captureKey(e:KeyEvent):Int {
        if(e.repeatCount!=0 || e.action!=KeyEvent.ACTION_DOWN || KeyEvent.isModifierKey(e.keyCode))return 0
        val code=e.keyCode+mods(e)
        return if(assignable(code))code else -1
    }

    private fun pref(c:Context)=c.getSharedPreferences("oryx2",Context.MODE_PRIVATE)
    fun selected(c:Context)=pref(c).getString("profile",PHONE)?:PHONE
    fun select(c:Context,name:String)=pref(c).edit().putString("profile",name).apply()
    fun game(c:Context)=pref(c).getString("target",GAME)?:GAME
    fun cloud(c:Context)=pref(c).getBoolean("cloud."+game(c),false)
    fun title(c:Context,pkg:String=game(c)):String {
        if(pkg==GAME)return "Brawl Stars"
        val label=pref(c).getString("title.$pkg",pkg)
        return if(pref(c).getBoolean("cloud.$pkg",false))"xCloud · $label" else label?:pkg
    }
    fun games(c:Context)=listOf(GAME)+(pref(c).getStringSet("games",emptySet())?:emptySet()).filter{it!=GAME}.sorted()
    fun choose(c:Context,pkg:String){
        require(pkg in games(c))
        pref(c).edit().putString("target",pkg).apply()
    }
    fun addGame(c:Context,pkg:String,title:String,cloud:Boolean){
        require(eligible(c,pkg))
        pref(c).edit().putStringSet("games",(games(c)+pkg).toSet()).putString("title.$pkg",title.take(60))
            .putBoolean("cloud.$pkg",cloud).putString("target",pkg).apply()
    }
    fun removeGame(c:Context,pkg:String) {
        if(pkg==GAME)return
        val e=pref(c).edit().putStringSet("games",(games(c)-pkg).toSet())
        if(game(c)==pkg)e.putString("target",GAME)
        pref(c).all.keys.filter{it.startsWith("game/$pkg/") || it=="cloud.$pkg" || it=="title.$pkg"}.forEach{e.remove(it)}
        e.apply()
    }
    val browsers=setOf("com.android.chrome","com.sec.android.app.sbrowser","org.mozilla.firefox",
        "com.microsoft.emmx","com.brave.browser","com.chrome.beta","com.google.android.apps.chrome")
    fun eligible(c:Context,pkg:String):Boolean = runCatching {
        val pm=c.packageManager
        val a=pm.getApplicationInfo(pkg,0)
        a.enabled && a.uid%100000>=10000 && pkg!=SELF && pkg!="dev.oryx.map" &&
            pkg!="moe.shizuku.privileged.api" && pm.getLaunchIntentForPackage(pkg)!=null &&
            (a.flags and ApplicationInfo.FLAG_SYSTEM==0 || pkg in browsers || a.category==ApplicationInfo.CATEGORY_GAME) &&
            pm.getPackagesForUid(a.uid)?.singleOrNull()==pkg
    }.getOrDefault(false)
    fun installed(c:Context):List<Pair<String,String>> {
        val pm=c.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
            .distinctBy{it.activityInfo.packageName}.filter{eligible(c,it.activityInfo.packageName)}
            .map{it.activityInfo.packageName to it.loadLabel(pm).toString().take(55)}
            .sortedBy{it.second.lowercase(Locale.ROOT)}
    }
    private fun base(c:Context,screen:String)="game/"+game(c)+"/"+screen+"/"
    fun variants(c:Context,screen:String)=listOf(DEFAULT)+(pref(c).getStringSet(base(c,screen)+"names",emptySet())?:emptySet())
        .filter{it!=DEFAULT}.sorted()
    fun active(c:Context,screen:String)=pref(c).getString(base(c,screen)+"active",DEFAULT)?:DEFAULT
    fun switch(c:Context,screen:String,v:String) {
        require(v in variants(c,screen))
        pref(c).edit().putString(base(c,screen)+"active",v).apply()
    }
    fun next(c:Context,screen:String):String {
        val all=variants(c,screen)
        val next=all[(all.indexOf(active(c,screen))+1)%all.size]
        switch(c,screen,next);return next
    }
    fun create(c:Context,screen:String,v:String,m:ControlMap) {
        val b=base(c,screen)
        require(v.isNotBlank() && v.length<=30 && v.none{it.isISOControl()} && v !in variants(c,screen))
        pref(c).edit().putStringSet(b+"names",(variants(c,screen)+v).toSet()).putString(b+"active",v)
            .putString(b+"data/"+v,encode(m)).apply()
    }
    fun delete(c:Context,screen:String) {
        val b=base(c,screen);val v=active(c,screen)
        if(v==DEFAULT)return
        pref(c).edit().remove(b+"data/"+v).putStringSet(b+"names",(variants(c,screen)-v).toSet())
            .putString(b+"active",DEFAULT).apply()
    }
    fun read(c:Context,name:String)=readVariant(c,name,active(c,name))
    fun readVariant(c:Context,name:String,variant:String):ControlMap {
        val raw=pref(c).getString(base(c,name)+"data/"+variant,null)
        if(raw!=null)runCatching{decode(raw)}.getOrNull()?.let{return it}
        return ControlMap().apply{if(cloud(c))xboxPreset()}
    }
    fun save(c:Context,name:String,m:ControlMap){
        m.link()
        pref(c).edit().putString(base(c,name)+"data/"+active(c,name),encode(m)).apply()
    }
    // Files contain layout data only. Imports cannot set the app, permissions, or start a session.
    fun encode(m:ControlMap):String {
        m.link()
        val j=JSONObject().put("oryX",2)
        val a=JSONArray()
        for(i in m.x.indices)a.put(JSONArray(listOf(m.enabled[i],m.x[i],m.y[i],m.kind[i],m.size[i],m.opacity[i],m.gain[i])))
        j.put("slots",a).put("keys",JSONArray(m.keys.toList()))
        j.put("tuning",JSONArray(listOf(m.sensitivity,m.horizontal,m.vertical,m.smooth,m.dead,m.walkRadius,m.aimRadius)))
        j.put("options",JSONArray(listOf(m.drag,m.invert,m.accelerate,m.fps,m.capture,m.reticle,m.fast,
            m.invisible,m.telemetry,m.showKeys,m.crossSize,m.crossColor)))
        j.put("input",JSONArray(listOf(m.xbox,m.altTriggers,m.startCursor,m.cursorStyle,
            m.cursorSize,m.cursorColor,m.cursorSpeed,m.minTouchMs)))
        return j.toString()
    }
    fun decode(raw:String):ControlMap {
        require(raw.length in 30..65536 && raw.count{it=='['||it=='{'}<64)
        val j=JSONObject(raw);require(j.getInt("oryX")==2)
        fun JSONArray.f(i:Int,min:Float,max:Float)=getDouble(i).toFloat().also{require(it in min..max)}
        val m=ControlMap()
        val slots=j.getJSONArray("slots");val keys=j.getJSONArray("keys")
        require(slots.length()==ControlMap.SLOTS && keys.length()==m.keys.size)
        for(i in m.x.indices){
            val a=slots.getJSONArray(i)
            m.enabled[i]=a.getBoolean(0)
            m.x[i]=a.f(1,0f,1f);m.y[i]=a.f(2,0f,1f)
            m.kind[i]=a.getInt(3).also{require(it in types.indices)}
            m.size[i]=a.f(4,.4f,2f);m.opacity[i]=a.f(5,.1f,1f);m.gain[i]=a.f(6,.01f,3f)
        }
        val used=mutableSetOf<Int>()
        for(i in m.keys.indices){
            val k=keys.getInt(i)
            require(k==0 || assignable(k) && used.add(k))
            m.keys[i]=k
        }
        val t=j.getJSONArray("tuning");val b=j.getJSONArray("options")
        m.sensitivity=t.f(0,.01f,3f);m.horizontal=t.f(1,.01f,3f);m.vertical=t.f(2,.01f,3f)
        m.smooth=t.f(3,0f,1f);m.dead=t.f(4,0f,.15f);m.walkRadius=t.f(5,.035f,.20f);m.aimRadius=t.f(6,.035f,.20f)
        m.drag=b.getBoolean(0);m.invert=b.getBoolean(1);m.accelerate=b.getBoolean(2)
        m.fps=b.getBoolean(3);m.capture=b.getBoolean(4);m.reticle=b.getBoolean(5)
        m.fast=b.getBoolean(6);m.invisible=b.getBoolean(7);m.telemetry=b.getBoolean(8);m.showKeys=b.getBoolean(9)
        m.crossSize=b.getInt(10).also{require(it in 4..32)}
        m.crossColor=b.getInt(11).also{require(it in 0..2)}
        j.optJSONArray("input")?.let{v->
            m.xbox=v.getBoolean(0)
            m.altTriggers=v.getBoolean(1)
            m.startCursor=v.getBoolean(2)
            m.cursorStyle=v.getInt(3).also{require(it in 0..3)}
            m.cursorSize=v.getInt(4).also{require(it in 12..48)}
            m.cursorColor=v.getInt(5).also{require(it in 0..4)}
            m.cursorSpeed=v.f(6,.1f,3f)
            m.minTouchMs=v.getInt(7).also{require(it in 0..90)}
        }
        m.kind[5]=ControlMap.TAP;m.kind[ControlMap.CAMERA]=ControlMap.LOOK
        m.link()
        return m
    }
}

fun ButtonState.read(e:MotionEvent):Int {
    val edge=e.actionMasked==MotionEvent.ACTION_BUTTON_PRESS || e.actionMasked==MotionEvent.ACTION_BUTTON_RELEASE
    return update(e.actionMasked,e.buttonState,if(edge)e.actionButton else 0)
}

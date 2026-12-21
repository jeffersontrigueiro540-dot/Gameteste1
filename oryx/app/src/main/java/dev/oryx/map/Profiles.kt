package dev.oryx.map

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent

object Profiles {
    const val PHONE="Celular"
    const val DEX="DeX"
    val actions=arrayOf("Avançar","Esquerda","Recuar","Direita","Ataque","Super","Acessório","Hipercarga")
    val slots=arrayOf("Movimento","Ataque","Super","Acessório","Hipercarga")
    fun keyName(code:Int):String=when(code) {
        -1 -> "M1"
        -2 -> "M2"
        -4 -> "M3"
        -8 -> "M4"
        -16 -> "M5"
        KeyEvent.KEYCODE_SPACE -> "Espaço"
        KeyEvent.KEYCODE_SHIFT_LEFT -> "Shift E"
        KeyEvent.KEYCODE_SHIFT_RIGHT -> "Shift D"
        KeyEvent.KEYCODE_CTRL_LEFT -> "Ctrl E"
        KeyEvent.KEYCODE_CTRL_RIGHT -> "Ctrl D"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace("DPAD_","").replace('_',' ')
    }
    fun assignable(k:Int)= k in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
        k in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
        k in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT ||
        k in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F7 || k in KeyEvent.KEYCODE_F10..KeyEvent.KEYCODE_F12 ||
        k in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 ||
        k in intArrayOf(62,59,60,113,114,66,55,56,69,70,76,-1,-2,-4,-8,-16)
    private fun pref(c:Context)=c.getSharedPreferences("manual_controls",Context.MODE_PRIVATE)
    fun selected(c:Context)=pref(c).getString("profile",PHONE)?:PHONE
    fun select(c:Context,name:String)=pref(c).edit().putString("profile",name).apply()
    fun read(c:Context,name:String):ControlMap {
        val p=pref(c)
        val m=ControlMap()
        for(i in m.keys.indices) {
            val key=p.getInt("$name.key$i",m.keys[i])
            if(assignable(key)) m.assign(i,key)
        }
        for(i in m.x.indices) {
            m.x[i]=p.getFloat("$name.x$i",m.x[i]).coerceIn(.015f,.985f)
            m.y[i]=p.getFloat("$name.y$i",m.y[i]).coerceIn(.015f,.985f)
        }
        m.walkRadius=p.getFloat("$name.walk",m.walkRadius).coerceIn(.035f,.20f)
        m.aimRadius=p.getFloat("$name.aim",m.aimRadius).coerceIn(.035f,.20f)
        m.sensitivity=p.getFloat("$name.sens",1f).coerceIn(.25f,3f)
        m.drag=p.getBoolean("$name.drag",false)
        return m
    }
    fun save(c:Context,name:String,m:ControlMap) {
        val e=pref(c).edit()
        for(i in m.keys.indices) e.putInt("$name.key$i",m.keys[i])
        for(i in m.x.indices) e.putFloat("$name.x$i",m.x[i]).putFloat("$name.y$i",m.y[i])
        e.putFloat("$name.walk",m.walkRadius).putFloat("$name.aim",m.aimRadius)
            .putFloat("$name.sens",m.sensitivity).putBoolean("$name.drag",m.drag).apply()
    }
}

fun mouseButtons(e:MotionEvent):Int {
    val mask=e.buttonState and 31
    return when(e.actionMasked) {
        MotionEvent.ACTION_BUTTON_PRESS -> (mask or e.actionButton) and 31
        MotionEvent.ACTION_BUTTON_RELEASE -> mask and e.actionButton.inv()
        MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP -> 0
        MotionEvent.ACTION_DOWN -> if(mask==0) 1 else mask
        else -> mask
    }
}

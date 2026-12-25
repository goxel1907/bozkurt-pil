package com.goxel.bozkurtpil

import android.content.Context
import android.content.SharedPreferences

class Ayar(ctx: Context) {
    val sp: SharedPreferences = ctx.getSharedPreferences("ayar", Context.MODE_PRIVATE)

    private fun bool(k: String, v: Boolean) = sp.getBoolean(k, v)
    private fun int(k: String, v: Int) = sp.getInt(k, v)
    fun yaz(k: String, v: Any) = sp.edit().apply {
        when (v) { is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); else -> putString(k, v.toString()) }
    }.apply()

    val acik get() = bool(ACIK, true)
    val katman get() = bool(KATMAN, false)
    val kolye get() = Kolye.bul(sp.getString(KOLYE, null))
    /** Boşsa kolyenin kendi teması kullanılır. */
    val tema get() = PilTema.entries.firstOrNull { it.name == sp.getString(TEMA, null) } ?: kolye.pil
    val pilGoster get() = bool(PIL, true)
    /** Ekran genişliğinin binde kaçında (pilin ortası). */
    val x get() = int(X, 885)
    /** Durum çubuğu ortasından dp sapma. */
    val y get() = int(Y, 0)
    val pilBoy get() = int(PIL_BOY, 17)
    val boy get() = int(BOY, 84)
    val zincir get() = int(ZINCIR, 26)
    /** Kendiliğinden salınım açısı (derece). */
    val salinim get() = int(SALINIM, 16)
    val sensor get() = bool(SENSOR, true)
    val dokun get() = bool(DOKUN, false)
    val sarjEkrani get() = bool(SARJ, true)
    val yataydaGizle get() = bool(YATAY, true)

    companion object {
        const val ACIK = "acik"; const val KATMAN = "katman"; const val KOLYE = "kolye"; const val TEMA = "tema"
        const val PIL = "pil"; const val X = "x"; const val Y = "y"; const val PIL_BOY = "pilBoy"; const val BOY = "boy"
        const val ZINCIR = "zincir"; const val SALINIM = "salinim"; const val SENSOR = "sensor"; const val DOKUN = "dokun"
        const val SARJ = "sarj"; const val YATAY = "yatay"
    }
}

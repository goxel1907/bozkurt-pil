package com.goxel.bozkurtpil

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/** Pencereleri, pili, sensörü ve ekran durumunu yönetir. İki servis de bunu kullanır. */
class Sahne(private val ctx: Context, private val tur: Int) : SharedPreferences.OnSharedPreferenceChangeListener, SensorEventListener {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val guc = ctx.getSystemService(PowerManager::class.java)
    private val sm = ctx.getSystemService(SensorManager::class.java)
    private val ayar = Ayar(ctx)
    private val dp = ctx.resources.displayMetrics.density
    private var sus: SusView? = null
    private var dokunma: View? = null
    private var sarjEkrani: SarjEkrani? = null
    private var ekranAcik = guc.isInteractive
    private var yuzde = 100; private var sarj = false; private var takili: Boolean? = null
    private var sarjAni = 0L
    private var sensorAcik = false

    private val alici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> pil(i)
                Intent.ACTION_SCREEN_OFF -> { ekranAcik = false; sarjKapat(); guncelle() }
                Intent.ACTION_SCREEN_ON -> {
                    ekranAcik = true; guncelle()
                    if (SystemClock.elapsedRealtime() - sarjAni < 4000 && takili == true) sarjGoster()
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> guncelle()
            }
        }
    }

    fun baslat() {
        ayar.sp.registerOnSharedPreferenceChangeListener(this)
        ctx.registerReceiver(alici, IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        })
        guncelle()
    }

    fun bitir() {
        ayar.sp.unregisterOnSharedPreferenceChangeListener(this)
        runCatching { ctx.unregisterReceiver(alici) }
        sarjKapat(); kaldir()
    }

    fun yapilandirma() = guncelle()

    override fun onSharedPreferenceChanged(s: SharedPreferences?, k: String?) {
        if (k == DENE) sarjGoster() else guncelle()
    }

    private fun pil(i: Intent) {
        val olcek = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        yuzde = (i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / olcek).coerceIn(0, 100)
        val tak = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        sarj = tak
        val onceki = takili; takili = tak
        sus?.let { it.yuzde = yuzde; it.sarj = sarj }
        if (onceki == false && tak) {
            sarjAni = SystemClock.elapsedRealtime()
            if (ekranAcik) sarjGoster()
        } else if (!tak) sarjKapat()
    }

    private fun gorunsun(): Boolean {
        val yatay = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return ayar.acik && ekranAcik && !(yatay && ayar.yataydaGizle)
    }

    private fun guncelle() {
        if (!gorunsun()) { kaldir(); return }
        val v = sus ?: SusView(ctx, ayar).also { it.yuzde = yuzde; it.sarj = sarj }
        v.pilCizilebilir = tur == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        v.uygula()
        val tasarruf = guc.isPowerSaveMode
        v.kareAraligi = if (tasarruf) 32_000_000L else 15_000_000L
        val ekranW = ekranGenisligi()
        val cubuk = cubukYuksekligi()
        val merkezX = ekranW * ayar.x / 1000f
        val merkezY = cubuk / 2f + ayar.y * dp
        val w = v.genislik.roundToInt(); val pay = 6 * dp
        v.ankrajX = w / 2f; v.pilY = v.pilBoy / 2 + pay
        val lp = pencere(w, (v.yukseklik + pay).roundToInt(), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        lp.x = (merkezX - w / 2f).roundToInt(); lp.y = (merkezY - v.pilY).roundToInt()
        // Android 12+: normal katman pencereleri en çok %80 opaksa altındaki dokunmaları engellemez.
        if (tur == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY && Build.VERSION.SDK_INT >= 31)
            lp.alpha = ctx.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
        if (sus == null) { if (ekle(v, lp)) { sus = v; v.baslat() } } else runCatching { wm.updateViewLayout(v, lp) }
        dokunmaKur(v, merkezX, merkezY)
        sensor(ayar.sensor && !tasarruf)
    }

    /** İsteğe bağlı küçük saydam pencere: yalnız kolyenin üstündeki dokunmaları alır. */
    @SuppressLint("ClickableViewAccessibility")
    private fun dokunmaKur(v: SusView, mx: Float, my: Float) {
        if (!ayar.dokun || sus == null) { dokunma?.let { runCatching { wm.removeView(it) } }; dokunma = null; return }
        val lp = pencere(v.kolyeEn.roundToInt(), v.kolyeYuk.roundToInt(), 0)
        lp.x = (mx - v.kolyeEn / 2).roundToInt(); lp.y = (my + v.kolyeUst).roundToInt()
        val d = dokunma
        if (d != null) { runCatching { wm.updateViewLayout(d, lp) }; return }
        val yeni = View(ctx).apply { setOnTouchListener { _, e -> sus?.let { it.dokunus(e, it.ankrajX - it.kolyeEn / 2, it.pilY + it.kolyeUst) } ?: false } }
        if (ekle(yeni, lp)) dokunma = yeni
    }

    private fun kaldir() {
        sensor(false)
        sus?.let { it.durdur(); runCatching { wm.removeView(it) } }; sus = null
        dokunma?.let { runCatching { wm.removeView(it) } }; dokunma = null
    }

    private fun sarjGoster() {
        if (!ayar.acik || !ayar.sarjEkrani || !ekranAcik || sarjEkrani != null) return
        val v = SarjEkrani(ctx, ayar, yuzde) { sarjKapat() }
        if (ekle(v, pencere(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, 0))) sarjEkrani = v
    }

    private fun sarjKapat() { sarjEkrani?.let { it.durdur(); runCatching { wm.removeView(it) } }; sarjEkrani = null }

    private fun ekle(v: View, lp: WindowManager.LayoutParams) = try { wm.addView(v, lp); true } catch (e: RuntimeException) {
        Log.w("BozkurtPil", "Pencere eklenemedi", e); false
    }

    private fun pencere(w: Int, h: Int, ek: Int) = WindowManager.LayoutParams(
        w, h, tur,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or ek,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    @Suppress("DEPRECATION")
    private fun ekranGenisligi(): Int =
        if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.width()
        else android.util.DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }.widthPixels

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun cubukYuksekligi(): Int {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id) else (24 * dp).roundToInt()
    }

    private fun sensor(ac: Boolean) {
        if (ac == sensorAcik) return
        sensorAcik = ac
        if (ac) sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        else { sm.unregisterListener(this); sus?.fizik?.let { it.gx = 0f; it.gy = Fizik.G } }
    }

    @Suppress("DEPRECATION")
    override fun onSensorChanged(e: SensorEvent) {
        val f = sus?.fizik ?: return
        val x = e.values[0]; val y = e.values[1]
        when (wm.defaultDisplay.rotation) {
            Surface.ROTATION_90 -> { f.gx = y; f.gy = x }
            Surface.ROTATION_270 -> { f.gx = -y; f.gy = -x }
            Surface.ROTATION_180 -> { f.gx = x; f.gy = -y }
            else -> { f.gx = -x; f.gy = y }
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    companion object { const val DENE = "sarjDene" }
}

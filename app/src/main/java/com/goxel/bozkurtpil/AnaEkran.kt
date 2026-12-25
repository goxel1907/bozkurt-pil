package com.goxel.bozkurtpil

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.util.concurrent.Executors

class AnaEkran : Activity(), SharedPreferences.OnSharedPreferenceChangeListener {
    private lateinit var ayar: Ayar
    private lateinit var onizleme: SusView
    private lateinit var durum: LinearLayout
    private val kartlar = mutableMapOf<Kolye, View>()
    private val temalar = mutableMapOf<PilTema, View>()
    private val isci = Executors.newFixedThreadPool(2)
    private val d by lazy { resources.displayMetrics.density }
    private fun dp(v: Int) = (v * d).toInt()

    private val pilAlici = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            onizleme.yuzde = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            onizleme.sarj = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ayar = Ayar(this)
        val kok = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(28)) }
        val kaydir = ScrollView(this).apply { isVerticalScrollBarEnabled = false; clipToPadding = false; addView(kok) }
        kaydir.setOnApplyWindowInsetsListener { v, i ->
            if (Build.VERSION.SDK_INT >= 30) i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { v.setPadding(it.left, it.top, it.right, it.bottom) }
            else @Suppress("DEPRECATION") v.setPadding(0, i.systemWindowInsetTop, 0, i.systemWindowInsetBottom)
            i
        }
        setContentView(kaydir)

        kok.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(yazi("Bozkurt Pil", 27f, BEYAZ, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(Switch(this@AnaEkran).apply {
                contentDescription = "Kolyeyi göster"; isChecked = ayar.acik
                setOnCheckedChangeListener { _, v -> ayar.yaz(Ayar.ACIK, v) }
            })
        })

        onizleme = SusView(this, ayar, true)
        kok.addView(sahneKutusu(), LinearLayout.LayoutParams(MATCH_PARENT, dp(350)).apply { topMargin = dp(12) })

        durum = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kok.addView(durum, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        baslik(kok, "Kolyeler")
        kok.addView(kolyeIzgara())
        baslik(kok, "Pil görünümü")
        kok.addView(temaSeridi())

        baslik(kok, "Yerleşim")
        kutu(kok) {
            surgu(it, "Sağ – sol", Ayar.X, ayar.x, 60, 960)
            surgu(it, "Yukarı – aşağı", Ayar.Y, ayar.y, -30, 60)
            surgu(it, "Kolye boyu", Ayar.BOY, ayar.boy, 48, 160)
            surgu(it, "Zincir uzunluğu", Ayar.ZINCIR, ayar.zincir, 8, 140)
            surgu(it, "Pil boyu", Ayar.PIL_BOY, ayar.pilBoy, 12, 34)
            surgu(it, "Salınım", Ayar.SALINIM, ayar.salinim, 0, 40)
        }
        baslik(kok, "Davranış")
        kutu(kok) {
            anahtar(it, "Pil göstergesi", "Yalnız Tam modda görünür", Ayar.PIL, ayar.pilGoster)
            anahtar(it, "Telefonu eğince sallansın", "Hareket sensörünü kullanır", Ayar.SENSOR, ayar.sensor)
            anahtar(it, "Şarj animasyonu", "Şarja takınca tam ekran gösterir", Ayar.SARJ, ayar.sarjEkrani)
            anahtar(it, "Parmakla sallama", "Kolyenin altında kalan düğmelere basılamaz", Ayar.DOKUN, ayar.dokun)
            anahtar(it, "Yatay ekranda gizle", "Video ve oyunlarda görünmez", Ayar.YATAY, ayar.yataydaGizle)
        }
        kok.addView(dugme("Şarj animasyonunu dene", false) {
            if (ErisimServisi.calisiyor || KatmanServisi.calisiyor) {
                if (!ayar.sarjEkrani || !ayar.acik) AlertDialog.Builder(this).setMessage("Önce “Şarj animasyonu” ve üstteki ana anahtar açık olmalı.").setPositiveButton("Tamam", null).show()
                else ayar.yaz(Sahne.DENE, System.currentTimeMillis().toString())
            } else AlertDialog.Builder(this).setMessage("Önce yukarıdan Tam mod ya da Basit mod açılmalı.").setPositiveButton("Tamam", null).show()
        })
        kok.addView(yazi("İnternet izni yoktur, hiçbir veri toplanmaz.\nKurt ve kılıç simgeleri: Lorc, game-icons.net (CC BY 3.0). 3B kurt modeli: CC0.", 12f, SOLUK).apply { setPadding(0, dp(20), 0, 0) })
        ayar.sp.registerOnSharedPreferenceChangeListener(this)
        secimleriGoster()
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(pilAlici, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onizleme.baslat(); KatmanServisi.baslat(this); durumGoster()
        durum.postDelayed(durumIzle, 500)
    }

    override fun onPause() { super.onPause(); unregisterReceiver(pilAlici); durum.removeCallbacks(durumIzle); onizleme.durdur() }
    override fun onDestroy() { ayar.sp.unregisterOnSharedPreferenceChangeListener(this); isci.shutdownNow(); super.onDestroy() }

    override fun onSharedPreferenceChanged(s: SharedPreferences?, k: String?) {
        yerlestir()
        if (k == Ayar.KOLYE || k == Ayar.TEMA) secimleriGoster()
    }

    // ------------------------------------------------------------ önizleme
    @SuppressLint("ClickableViewAccessibility")
    private fun sahneKutusu() = object : FrameLayout(this) {
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (kolyede(e)) parent.requestDisallowInterceptTouchEvent(true)
            return false
        }
    }.apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF3A1216.toInt(), 0xFF1A1012.toInt())).apply { cornerRadius = 22 * d }
        clipToOutline = true
        addView(onizleme, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        onizleme.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> yerlestir() }
        onizleme.setOnTouchListener { _, e ->
            // Kolyenin dışına başlayan dokunuş sayfayı kaydırır.
            if (e.actionMasked == MotionEvent.ACTION_DOWN && !kolyede(e)) false else onizleme.dokunus(e, 0f, 0f)
        }
    }

    private fun kolyede(e: MotionEvent) = kotlin.math.abs(e.x - onizleme.ankrajX) < onizleme.kolyeEn * .75f

    private fun yerlestir() { onizleme.uygula(); onizleme.ankrajX = onizleme.width / 2f; onizleme.pilY = onizleme.pilBoy / 2 + dp(20); onizleme.invalidate() }

    // ------------------------------------------------------------ kurulum durumu
    private var sonTam: Boolean? = null
    /** Sistem servisi geç bağlayabilir ya da kapatabilir; ekran açıkken izle. */
    private val durumIzle = object : Runnable {
        override fun run() { if (sonTam != ErisimServisi.calisiyor) durumGoster(); durum.postDelayed(this, 500) }
    }

    private fun durumGoster() {
        durum.removeAllViews()
        val tam = ErisimServisi.calisiyor; sonTam = tam
        val basit = ayar.katman && Settings.canDrawOverlays(this)
        if (tam) {
            durum.addView(yazi("Tam mod açık. Kolye durum çubuğunda sallanıyor.", 15f, YESIL).apply { setPadding(0, dp(14), 0, 0) })
            return
        }
        kutu(durum, dp(14)) {
            it.addView(yazi("Tam mod", 18f, BEYAZ, true))
            it.addView(yazi("Pil ve kolye durum çubuğunun üstünde durur. Erişilebilirlik izni ister; ekranını okumaz.", 14f, SOLUK).apply { setPadding(0, dp(4), 0, 0) })
            it.addView(dugme("Erişilebilirlik ayarını aç", true) {
                AlertDialog.Builder(this).setTitle("Bozkurt Pil’i bul")
                    .setMessage("Açılacak ekranda:\n\n1. “Genel” sekmesinde en alta in.\n2. “İndirilen uygulamalar”a dokun.\n3. “Bozkurt Pil”i seç ve anahtarı aç.\n\nBazı telefonlarda bu bölümün adı “Yüklü uygulamalar”dır.")
                    .setPositiveButton("Ayarı aç") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    .setNegativeButton("Vazgeç", null).show()
            })
            it.addView(dugme("“Kısıtlanmış ayar” uyarısı çıktı", false) {
                AlertDialog.Builder(this).setTitle("Kısıtlanmış ayarı aç")
                    .setMessage("Android, mağaza dışından kurulan uygulamalarda bu izni önce kilitler. Aşağıdaki seçenek, anahtarı bir kez açmayı denedikten sonra görünür.\n\n1. Açılacak uygulama bilgisi ekranında sağ üstteki ⋮ simgesine dokun.\n2. “Kısıtlanmış ayarlara izin ver”i seç.\n3. Buraya dönüp erişilebilirlik ayarından Bozkurt Pil’i aç.")
                    .setPositiveButton("Uygulama bilgisini aç") { _, _ -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                    .setNegativeButton("Vazgeç", null).show()
            })
        }
        kutu(durum, dp(10)) {
            it.addView(yazi("Basit mod", 18f, BEYAZ, true))
            it.addView(yazi(if (basit) "Açık. Kolye sistemin pil simgesinden sarkıyor." else "Daha az izin ister. Temalı pil görünmez, kolye sistemin kendi pil simgesinden sarkar.", 14f, if (basit) YESIL else SOLUK).apply { setPadding(0, dp(4), 0, 0) })
            it.addView(dugme(if (basit) "Basit modu kapat" else "Basit modu aç", false) { if (basit) katmanKapat() else katmanAc() })
        }
    }

    private fun katmanAc() {
        ayar.yaz(Ayar.KATMAN, true)
        if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        else { KatmanServisi.baslat(this); durumGoster() }
    }

    private fun katmanKapat() { ayar.yaz(Ayar.KATMAN, false); stopService(Intent(this, KatmanServisi::class.java)); durumGoster() }

    // ------------------------------------------------------------ seçimler
    private fun kolyeIzgara() = GridLayout(this).apply {
        columnCount = 3
        Kolye.entries.forEach { k ->
            val resim = ImageView(this@AnaEkran).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            isci.execute { val b = gorsel("buyuk/${k.id}.webp", 2); runOnUiThread { resim.setImageBitmap(b) } }
            val kart = LinearLayout(this@AnaEkran).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(6), dp(10), dp(6), dp(10))
                addView(resim, LinearLayout.LayoutParams(MATCH_PARENT, dp(104)))
                addView(yazi(k.ad, 13f, BEYAZ).apply { gravity = Gravity.CENTER; minLines = 2; setPadding(0, dp(6), 0, 0) })
                contentDescription = k.ad
                setOnClickListener { ayar.yaz(Ayar.KOLYE, k.id); onizleme.fizik.it(1.2f) }
            }
            kartlar[k] = kart
            addView(kart, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0; setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
    }

    private fun temaSeridi() = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(this@AnaEkran).apply {
            PilTema.entries.forEach { t ->
                val v = LinearLayout(this@AnaEkran).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(14), dp(14), dp(14), dp(10))
                    addView(object : View(this@AnaEkran) {
                        val c = PilCizer(context)
                        override fun onDraw(k: Canvas) = c.ciz(k, 0f, 0f, height.toFloat(), 67, false, t, 0f)
                    }, LinearLayout.LayoutParams((dp(34) * PilCizer.ORAN).toInt() + 1, dp(34)))
                    addView(yazi(t.ad, 13f, BEYAZ).apply { setPadding(0, dp(8), 0, 0) })
                    contentDescription = t.ad
                    setOnClickListener { ayar.yaz(Ayar.TEMA, if (ayar.sp.getString(Ayar.TEMA, null) == t.name) "" else t.name) }
                }
                temalar[t] = v
                addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { setMargins(dp(4), 0, dp(4), 0) })
            }
        })
    }

    private fun secimleriGoster() {
        kartlar.forEach { (k, v) -> v.background = zemin(k == ayar.kolye); v.isSelected = k == ayar.kolye }
        temalar.forEach { (t, v) -> v.background = zemin(t == ayar.tema); v.isSelected = t == ayar.tema }
    }

    // ------------------------------------------------------------ parçalar
    private fun zemin(secili: Boolean) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), GradientDrawable().apply {
        cornerRadius = 16 * d; setColor(if (secili) 0xFF3A2A17.toInt() else KART); if (secili) setStroke(dp(2), ALTIN)
    }, null)

    private fun yazi(m: String, b: Float, r: Int, kalin: Boolean = false) = TextView(this).apply {
        text = m; textSize = b; setTextColor(r); if (kalin) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setLineSpacing(0f, 1.12f)
    }

    private fun baslik(k: LinearLayout, m: String) = k.addView(yazi(m, 19f, ALTIN, true).apply { setPadding(dp(2), dp(26), 0, dp(10)) })

    private fun kutu(k: LinearLayout, ust: Int = 0, ic: (LinearLayout) -> Unit) = k.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply { cornerRadius = 18 * d; setColor(KART) }; ic(this)
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ust })

    private fun dugme(m: String, ana: Boolean, tik: () -> Unit) = yazi(m, 15f, BEYAZ, true).apply {
        gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(14), dp(8), dp(14), dp(8))
        background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), GradientDrawable().apply {
            cornerRadius = 14 * d; if (ana) setColor(KIRMIZI) else { setColor(0); setStroke(dp(1), 0x55FFFFFF) }
        }, null)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) }
        setOnClickListener { tik() }
    }

    private fun surgu(k: LinearLayout, ad: String, anahtar: String, deger: Int, enAz: Int, enCok: Int) {
        k.addView(yazi(ad, 15f, BEYAZ).apply { setPadding(0, dp(6), 0, 0) })
        k.addView(SeekBar(this).apply {
            max = enCok - enAz; progress = deger - enAz; contentDescription = ad
            progressTintList = ColorStateList.valueOf(ALTIN); thumbTintList = ColorStateList.valueOf(ALTIN)
            setPadding(dp(10), dp(12), dp(10), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, kul: Boolean) { if (kul) ayar.yaz(anahtar, p + enAz) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun anahtar(k: LinearLayout, ad: String, aciklama: String, anahtar: String, deger: Boolean) {
        val s = Switch(this).apply { isChecked = deger; contentDescription = ad; setOnCheckedChangeListener { _, v -> ayar.yaz(anahtar, v) } }
        k.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8))
            addView(LinearLayout(this@AnaEkran).apply {
                orientation = LinearLayout.VERTICAL; addView(yazi(ad, 15f, BEYAZ)); addView(yazi(aciklama, 13f, SOLUK))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(s); setOnClickListener { s.toggle() }
        })
    }

    private companion object {
        const val BEYAZ = 0xFFF7F1EA.toInt(); const val SOLUK = 0xFFB5A79F.toInt(); const val ALTIN = 0xFFE0AC4B.toInt()
        const val KIRMIZI = 0xFFC8101E.toInt(); const val KART = 0xFF1D1617.toInt(); const val YESIL = 0xFF7FD09A.toInt()
    }
}

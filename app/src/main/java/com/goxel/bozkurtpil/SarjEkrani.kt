package com.goxel.bozkurtpil

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Şarja takılınca birkaç saniye görünen tam ekran animasyon. Dokununca kapanır. */
@SuppressLint("ViewConstructor")
class SarjEkrani(ctx: Context, ayar: Ayar, private val yuzde: Int, private val bitti: () -> Unit) : View(ctx), Choreographer.FrameCallback {
    private val dp = resources.displayMetrics.density
    private val fizik = Fizik().apply { hedef = .2f }
    private val cizer = KolyeCizer(ctx).apply { zincirYukle(ayar.kolye.metal) }
    private val buyuk = ctx.gorsel("buyuk/${ayar.kolye.id}.webp")
    private val tema = ayar.tema
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = Color.WHITE }
    private val kamera = Camera(); private val m = Matrix(); private val r = RectF()
    private val kivilcim = List(46) { FloatArray(4) { Random.nextFloat() } }
    private var isik: Shader? = null
    private var son = 0L; private var sn = 0f; private var kapanis = SURE; private var durdu = false
    private var kolyeBoy = 0f
    init { alpha = 0f }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        kolyeBoy = min(w * .74f, h * .36f)
        fizik.kur(h * .15f, kolyeBoy * Kolye.KOL, .75f)
        isik = RadialGradient(w / 2f, h * .36f, h * .55f, intArrayOf((tema.ust and 0xFFFFFF) or 0x8C000000.toInt(), (tema.alt and 0xFFFFFF) or 0x33000000, 0), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); Choreographer.getInstance().postFrameCallback(this) }
    fun durdur() { durdu = true; Choreographer.getInstance().removeFrameCallback(this) }

    override fun doFrame(t: Long) {
        if (durdu) return
        // Takılan kare süreyi yutmasın: her karede en çok 50 ms ilerle.
        val dt = if (son == 0L) 0f else min((t - son) / 1e9f, .05f)
        fizik.ilerle(dt); son = t; sn += dt
        if (sn > kapanis + SOLMA) { bitti(); return }
        alpha = min(1f, sn / .35f) * (1 - ((sn - kapanis) / SOLMA).coerceIn(0f, 1f))
        invalidate(); Choreographer.getInstance().postFrameCallback(this)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) kapanis = min(kapanis, sn); return true }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawColor(0xF00B0809.toInt())
        p.shader = isik; c.drawRect(0f, 0f, w, h, p); p.shader = null
        for (k in kivilcim) {
            val t = (k[1] + sn * (.06f + .12f * k[2])) % 1f
            p.color = 0xFFD98A; p.alpha = (220 * sin(t * Math.PI).toFloat() * (.55f + .45f * sin(sn * 6 + k[3] * 20))).toInt().coerceIn(0, 255)
            c.drawCircle(w * k[0] + sin(sn + k[3] * 9) * 12 * dp, h * (1 - t), (1f + 2.2f * k[3]) * dp, p)
        }
        p.alpha = 255; p.color = Color.WHITE
        cizer.zincir(c, fizik, w / 2, -4 * dp, 26 * dp)
        buyuk?.let { b ->
            cizer.yerlestir(c, fizik, w / 2, -4 * dp, kolyeBoy) {
                kamera.save(); kamera.setLocation(0f, 0f, -14f); kamera.rotateY(fizik.yaw * .55f); kamera.getMatrix(m); kamera.restore()
                c.concat(m); c.drawBitmap(b, null, cizer.alan(), p)
            }
        }
        // yüzde ve dolum çubuğu
        val y = h * .70f
        yazi.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); yazi.textSize = 76 * dp
        c.drawText("%$yuzde", w / 2, y, yazi)
        val bw = min(w * .62f, 300 * dp); val by = y + 26 * dp; val bh = 10 * dp
        r.set(w / 2 - bw / 2, by, w / 2 + bw / 2, by + bh); p.color = 0x33FFFFFF; c.drawRoundRect(r, bh / 2, bh / 2, p)
        val t = (sn / 1.1f).coerceIn(0f, 1f); val dolum = 1 - (1 - t) * (1 - t) * (1 - t)
        r.right = r.left + bw * yuzde / 100f * dolum; p.color = if (tema == PilTema.GECE) tema.cerceveAcik else tema.ust; c.drawRoundRect(r, bh / 2, bh / 2, p)
        yazi.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); yazi.textSize = 17 * dp
        c.drawText(if (yuzde >= 100) "Pil dolu" else "Şarj oluyor", w / 2, by + 44 * dp, yazi)
        yazi.typeface = Typeface.create("serif", Typeface.ITALIC); yazi.textSize = 19 * dp; yazi.color = 0xFFF2CF86.toInt()
        c.drawText("Ne mutlu Türk’üm diyene!", w / 2, h * .90f, yazi); yazi.color = Color.WHITE
    }

    private companion object { const val SURE = 5f; const val SOLMA = .45f }
}

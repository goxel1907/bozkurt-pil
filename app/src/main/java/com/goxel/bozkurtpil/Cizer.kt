package com.goxel.bozkurtpil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

fun Context.gorsel(yol: String, ornek: Int = 1): Bitmap? = try {
    assets.open(yol).use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
            inSampleSize = ornek
            inPreferredConfig = Bitmap.Config.HARDWARE
        })
    }
} catch (e: java.io.IOException) { null }

/** Zinciri ve kolyeyi fizik durumuna göre çizer. */
class KolyeCizer(private val ctx: Context) {
    private var tablo: Bitmap? = null
    private var yuz: Bitmap? = null
    private var yan: Bitmap? = null
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val src = Rect(); private val dst = RectF()

    fun yukle(k: Kolye) {
        tablo = ctx.gorsel("kolye/${k.id}.webp")
        zincirYukle(k.metal)
    }

    fun zincirYukle(m: Metal) {
        yuz = ctx.gorsel("zincir/${m.dosya}_yuz.webp"); yan = ctx.gorsel("zincir/${m.dosya}_yan.webp")
    }

    fun zincir(c: Canvas, f: Fizik, ax: Float, ay: Float, halka: Float) {
        val a = yuz ?: return; val b = yan ?: return
        val aralik = halka * .52f; val en = halka * .75f
        for (tur in 0..1) {                         // önce yandan görünen halkalar, üstüne yüzü dönükler
            var kalan = aralik * .5f; var n = 0
            for (i in 0 until Fizik.HALKA) {
                val dx = f.x[i + 1] - f.x[i]; val dy = f.y[i + 1] - f.y[i]; val l = hypot(dx, dy)
                val der = -Math.toDegrees(atan2(dx, dy).toDouble()).toFloat()
                while (kalan < l) {
                    if (n % 2 == tur) {
                        c.save(); c.translate(ax + f.x[i] + dx * kalan / l, ay + f.y[i] + dy * kalan / l); c.rotate(der)
                        dst.set(-en / 2, -halka / 2, en / 2, halka / 2)
                        c.drawBitmap(if (tur == 0) b else a, null, dst, p); c.restore()
                    }
                    n++; kalan += aralik
                }
                kalan -= l
            }
        }
    }

    fun kolye(c: Canvas, f: Fizik, ax: Float, ay: Float, h: Float) {
        val t = tablo ?: return
        val i = ((f.yaw + Kolye.YAW) / (2 * Kolye.YAW) * (Kolye.KARE - 1)).roundToInt().coerceIn(0, Kolye.KARE - 1)
        val w = t.width / Kolye.SUTUN; val sh = t.height / ((Kolye.KARE + Kolye.SUTUN - 1) / Kolye.SUTUN)
        src.set(i % Kolye.SUTUN * w, i / Kolye.SUTUN * sh, i % Kolye.SUTUN * w + w, i / Kolye.SUTUN * sh + sh)
        yerlestir(c, f, ax, ay, h) { c.drawBitmap(t, src, dst, p) }
    }

    inline fun yerlestir(c: Canvas, f: Fizik, ax: Float, ay: Float, h: Float, ciz: () -> Unit) {
        c.save(); c.translate(ax + f.x[Fizik.HALKA], ay + f.y[Fizik.HALKA]); c.rotate(-Math.toDegrees(f.aci.toDouble()).toFloat())
        kutu(h); ciz(); c.restore()
    }

    fun kutu(h: Float) = dst.set(-h * Kolye.EN_BOY / 2, -h * Kolye.PIVOT, h * Kolye.EN_BOY / 2, h * (1 - Kolye.PIVOT))
    fun alan() = dst
}

/** Metal çerçeveli, mineli pil. Her boyutta vektör olarak çizilir. */
class PilCizer(ctx: Context) {
    private val kurt: Drawable = ctx.getDrawable(R.drawable.kurt)!!.mutate()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val yazi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textAlign = Paint.Align.CENTER; color = Color.WHITE
    }
    private val r = RectF(); private val yol = Path(); private val simsek = Path()
    private var golgeAnahtar = 0L
    private var cerceve: Shader? = null; private var dolu: Shader? = null; private var cam: Shader? = null

    fun ciz(c: Canvas, sol: Float, ust: Float, h: Float, yuzde: Int, sarj: Boolean, t: PilTema, sn: Float) {
        val w = h * ORAN; val uc = h * .13f; val kal = h * .085f; val yar = h * .30f
        val anahtar = (sol.toBits().toLong() shl 32) xor (ust.toBits().toLong() * 31) xor (h.toBits().toLong() * 131) xor t.ordinal.toLong()
        if (anahtar != golgeAnahtar || cerceve == null) {
            golgeAnahtar = anahtar
            cerceve = LinearGradient(0f, ust, 0f, ust + h, intArrayOf(t.cerceveAcik, t.cerceveKoyu, t.cerceveAcik, t.cerceveKoyu), floatArrayOf(0f, .45f, .62f, 1f), Shader.TileMode.CLAMP)
            dolu = LinearGradient(0f, ust, 0f, ust + h, t.ust, t.alt, Shader.TileMode.CLAMP)
            cam = LinearGradient(0f, ust, 0f, ust + h * .5f, 0x73FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP)
        }
        // gövde + uç
        p.shader = cerceve; p.color = Color.BLACK
        r.set(sol + w - uc * 1.6f, ust + h * .30f, sol + w, ust + h * .70f); c.drawRoundRect(r, uc * .5f, uc * .5f, p)
        val gw = w - uc
        r.set(sol, ust, sol + gw, ust + h); c.drawRoundRect(r, yar, yar, p)
        p.shader = null
        r.inset(kal, kal); p.color = 0xFF17130F.toInt(); c.drawRoundRect(r, yar - kal, yar - kal, p)

        yol.rewind(); yol.addRoundRect(r, yar - kal, yar - kal, Path.Direction.CW)
        c.save(); c.clipPath(yol)
        val dusuk = yuzde <= 15 && !sarj
        p.shader = dolu; p.alpha = 80; c.drawRect(r, p)
        p.alpha = if (dusuk) (170 + 85 * sin(sn * 4f)).toInt() else 255
        val son = r.left + r.width() * yuzde / 100f
        c.drawRect(r.left, r.top, son, r.bottom, p); p.shader = null; p.alpha = 255
        if (sarj) {                                  // dolum boyunca akan ışık
            val b = h * .9f; val x = r.left - b + (sn * .55f % 1f) * (max(son, r.left + h) - r.left + 2 * b)
            c.save(); c.clipRect(r.left, r.top, max(son, r.left + h * .3f), r.bottom)
            p.color = 0x59FFFFFF; yol.rewind(); yol.moveTo(x, r.bottom); yol.lineTo(x + b * .45f, r.top); yol.lineTo(x + b * .85f, r.top); yol.lineTo(x + b * .4f, r.bottom); yol.close()
            c.drawPath(yol, p); c.restore()
        }
        val cy = ust + h / 2
        val ex = sol + h * .60f
        if (t.kurt) {
            val k = (h * .33f); kurt.setBounds((ex - k).toInt(), (cy - k).toInt(), (ex + k).toInt(), (cy + k).toInt()); kurt.draw(c)
        } else ayYildiz(c, ex, cy, h * .30f)

        yazi.textSize = h * if (yuzde < 100) .68f else if (sarj) .54f else .62f
        yazi.setShadowLayer(h * .07f, 0f, h * .03f, 0xB0000000.toInt())
        val yx = sol + h * 1.08f + (gw - h * 1.08f - kal) / 2 - if (sarj) h * .17f else 0f
        c.drawText(yuzde.toString(), yx, cy - (yazi.ascent() + yazi.descent()) / 2, yazi)
        if (sarj) {
            val bx = sol + gw - kal - h * .19f; val b = h * .23f
            simsek.rewind(); simsek.moveTo(bx + b * .25f, cy - b); simsek.lineTo(bx - b * .55f, cy + b * .15f); simsek.lineTo(bx - b * .02f, cy + b * .15f)
            simsek.lineTo(bx - b * .25f, cy + b); simsek.lineTo(bx + b * .55f, cy - b * .2f); simsek.lineTo(bx + b * .05f, cy - b * .2f); simsek.close()
            p.color = 0xFFFFE27A.toInt(); c.drawPath(simsek, p)
        }
        p.shader = cam; r.bottom = ust + h * .47f; c.drawRect(r, p); p.shader = null
        c.restore()
    }

    /** Türk Bayrağı Kanunu oranlarıyla ay yıldız; [k] ayın dış yarıçapı. */
    private fun ayYildiz(c: Canvas, cx: Float, cy: Float, k: Float) {
        val g = k / .25f; val x0 = cx - .62f * g
        yol.rewind(); yol.fillType = Path.FillType.WINDING
        val dis = Path().apply { addCircle(x0 + .5f * g, cy, .25f * g, Path.Direction.CW) }
        val ic = Path().apply { addCircle(x0 + .5625f * g, cy, .2f * g, Path.Direction.CW) }
        dis.op(ic, Path.Op.DIFFERENCE); yol.addPath(dis)
        val sx = x0 + .8208f * g; val sr = .125f * g
        for (i in 0 until 5) {
            val a = PI.toFloat() + i * 4 * PI.toFloat() / 5
            if (i == 0) yol.moveTo(sx + sr * cos(a), cy + sr * sin(a)) else yol.lineTo(sx + sr * cos(a), cy + sr * sin(a))
        }
        yol.close(); p.shader = null; p.color = Color.WHITE; c.drawPath(yol, p)
    }

    companion object { const val ORAN = 2.55f }
}

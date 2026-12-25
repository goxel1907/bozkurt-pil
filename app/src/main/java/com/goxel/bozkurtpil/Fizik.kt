package com.goxel.bozkurtpil

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Zincir + kolye sarkacı (Verlet). Android'e bağımlı değildir, birim testlidir.
 * Nokta 0 pile asılı uç, nokta [HALKA] kolyenin halkası, nokta [HALKA]+1 kolyenin ağırlık merkezi.
 * Birim piksel; y aşağı doğru artar.
 */
class Fizik {
    val x = FloatArray(N); val y = FloatArray(N)
    private val ox = FloatArray(N); private val oy = FloatArray(N)
    private val boy = FloatArray(N - 1)
    private var toplam = 1f
    private var birikim = 0f
    private var zaman = 0f

    /** Sensörden gelen yerçekimi (m/s², ekran eksenleri). */
    @Volatile var gx = 0f
    @Volatile var gy = G
    /** Kendiliğinden salınımın hedef açısı (radyan). */
    var hedef = 0.28f

    /** Kolyenin kendi ekseninde dönüşü (derece). */
    var yaw = 0f; private set
    private var yawHiz = 0f

    /** Kolyenin düşeyle açısı (radyan, sağa pozitif). */
    val aci get() = atan2(x[N - 1] - x[HALKA], y[N - 1] - y[HALKA])
    /** Bütün sarkacın düşeyle açısı. */
    val genelAci get() = atan2(x[N - 1] - x[0], y[N - 1] - y[0])

    fun kur(zincir: Float, kol: Float, baslangic: Float = 0.35f) {
        for (i in 0 until HALKA) boy[i] = max(0.5f, zincir / HALKA)
        boy[HALKA] = max(1f, kol)
        toplam = boy.sum()
        x[0] = 0f; y[0] = 0f
        for (i in 1 until N) {
            x[i] = x[i - 1] + boy[i - 1] * sin(baslangic); y[i] = y[i - 1] + boy[i - 1] * cos(baslangic)
        }
        x.copyInto(ox); y.copyInto(oy)
        birikim = 0f
    }

    /** Fiske: yatay hız ver ([guc] 1 = belirgin savrulma). */
    fun it(guc: Float) {
        val dv = guc.coerceIn(-3f, 3f) * toplam * 3.2f * DT
        for (i in 1 until N) ox[i] -= dv * i / (N - 1)
        yawHiz += guc.coerceIn(-3f, 3f) * 160f
    }

    /** Parmakla sürükleme: ağırlık merkezini verilen noktaya çeker. */
    fun cek(px: Float, py: Float) {
        x[N - 1] += (px - x[N - 1]) * 0.45f; y[N - 1] += (py - y[N - 1]) * 0.45f
    }

    fun ilerle(sn: Float) {
        birikim += min(sn, 0.1f)
        while (birikim >= DT) { adim(); birikim -= DT }
    }

    private fun adim() {
        zaman += DT
        // Küçük bir süs ağır başlı sallansın diye periyot gerçekteki yerine ~PERIYOT sn seçilir.
        val olcek = toplam * (2 * PI.toFloat() / PERIYOT).let { it * it } / G
        // Telefon masada yatarken ya da ters tutulurken de kolye aşağı sarkar.
        val ax = gx.coerceIn(-SINIR, SINIR) * olcek
        val ay = gy.coerceIn(G * .45f, SINIR) * olcek

        // Kendiliğinden salınım: genlik hedefin altındaysa hareket yönünde hafifçe besle, üstündeyse söndür.
        val vx = (x[N - 1] - ox[N - 1]) / DT
        val w0 = 2 * PI.toFloat() / PERIYOT
        val denge = atan2(ax, ay)
        val g = hypot((genelAci - denge) * toplam, vx / w0) / toplam
        val eksik = ((hedef - g) / max(hedef, .05f)).coerceIn(-1f, 1f)
        val yon = if (abs(vx) < 1e-3f) sin(zaman * w0) else vx / (abs(vx) + toplam * .15f)
        val besle = if (hedef > 0.01f && eksik > 0) eksik * yon * toplam * 7f * hedef else 0f

        for (i in 1 until N) {
            val hx = (x[i] - ox[i]) * SONUM; val hy = (y[i] - oy[i]) * SONUM
            ox[i] = x[i]; oy[i] = y[i]
            x[i] += hx + (ax + besle * i / (N - 1)) * DT * DT
            y[i] += hy + ay * DT * DT
        }
        repeat(14) {
            for (i in 0 until N - 1) {
                val dx = x[i + 1] - x[i]; val dy = y[i + 1] - y[i]
                val d = max(1e-4f, hypot(dx, dy)); val k = (d - boy[i]) / d
                // Kolye zincirden çok daha ağırdır.
                val ma = if (i == 0) 0f else 1f
                val mb = if (i + 1 == N - 1) .12f else 1f
                val t = ma + mb
                x[i] += dx * k * ma / t; y[i] += dy * k * ma / t
                x[i + 1] -= dx * k * mb / t; y[i + 1] -= dy * k * mb / t
            }
        }
        // Sert savrulmada bile zincir gözle görülür biçimde uzamasın: boyları asılı uçtan başlayarak kesinleştir.
        for (i in 0 until N - 1) {
            val dx = x[i + 1] - x[i]; val dy = y[i + 1] - y[i]; val k = boy[i] / max(1e-4f, hypot(dx, dy))
            x[i + 1] = x[i] + dx * k; y[i + 1] = y[i] + dy * k
        }
        sinirla()

        val yawHedef = 20f * sin(zaman * .83f) * min(1f, hedef / .2f) + vx / toplam * 5f
        yawHiz += ((yawHedef - yaw) * 22f - yawHiz * 1.9f) * DT
        yaw += yawHiz * DT
        if (abs(yaw) > Y_MAX) { yaw = Y_MAX * if (yaw > 0) 1 else -1; yawHiz *= -.35f }
    }

    /** Pencerenin dışına taşmasın: genel açı ±[ACI_MAX]. */
    private fun sinirla() {
        val a = genelAci
        if (abs(a) <= ACI_MAX) return
        val d = ACI_MAX * (if (a > 0) 1 else -1) - a
        val c = cos(-d); val s = sin(-d)
        for (i in 1 until N) {
            val px = x[i]; val py = y[i]
            x[i] = px * c - py * s; y[i] = px * s + py * c
            ox[i] = x[i] + (x[i] - ox[i]) * .2f; oy[i] = y[i]
        }
    }

    companion object {
        const val HALKA = 5
        const val N = HALKA + 2
        const val G = 9.81f
        const val DT = 1f / 120f
        const val PERIYOT = 1.55f
        const val ACI_MAX = 1.05f
        const val Y_MAX = 40f
        private const val SINIR = 26f
        private const val SONUM = .9972f
    }
}

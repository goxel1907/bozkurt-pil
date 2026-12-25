package com.goxel.bozkurtpil

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.sin

/** Pil + zincir + kolye. Hem durum çubuğu penceresinde hem uygulama içi önizlemede kullanılır. */
@SuppressLint("ViewConstructor")
class SusView(ctx: Context, private val ayar: Ayar, private val onizleme: Boolean = false) : View(ctx), Choreographer.FrameCallback {
    val fizik = Fizik()
    private val pil = PilCizer(ctx)
    private val kolyeCizer = KolyeCizer(ctx)
    private val yog = resources.displayMetrics.density
    private var dp = yog
    private var yuklu: Kolye? = null
    private var son = 0L
    private var bas = 0L
    private var calisiyor = false

    var yuzde = 100; set(v) { if (field != v) { field = v; invalidate() } }
    var sarj = false; set(v) { if (field != v) { field = v; fizik.it(if (v) 1.4f else -.9f); invalidate() } }
    /** Basit modda kapalıdır: sistem simgeleri önde kaldığı için kolye sistemin pilinden sarkar. */
    var pilCizilebilir = true
    private val pilVar get() = ayar.pilGoster && pilCizilebilir
    /** İki kare arası en az süre (ns). */
    var kareAraligi = 15_000_000L

    private var kolyeBoy = 0f; private var zincirBoy = 0f; var pilBoy = 0f; private set
    /** Pilin ortasının görünüm içindeki yeri. */
    var ankrajX = 0f; var pilY = 0f
    private val asma get() = pilY + if (pilVar || !pilCizilebilir) pilBoy * .46f else 0f

    fun uygula() {
        if (yuklu != ayar.kolye) { yuklu = ayar.kolye; kolyeCizer.yukle(ayar.kolye) }
        // Önizleme kutusuna sığan en büyük ölçek (en çok 1.9 kat)
        if (onizleme && height > 0) dp = yog * ((height / yog - 40) / (ayar.pilBoy + ayar.zincir + ayar.boy)).coerceIn(.5f, 1.9f)
        pilBoy = ayar.pilBoy * dp; kolyeBoy = ayar.boy * dp
        val z = ayar.zincir * dp
        fizik.hedef = Math.toRadians(ayar.salinim.toDouble()).toFloat()
        if (z != zincirBoy || sonKol != kolyeBoy * Kolye.KOL) {
            zincirBoy = z; sonKol = kolyeBoy * Kolye.KOL
            fizik.kur(z, sonKol)
        }
        invalidate()
    }
    private var sonKol = 0f

    /** Sarkacın ulaşabileceği alan. */
    val menzil get() = zincirBoy + kolyeBoy
    val genislik get() = 2 * (menzil * sin(Fizik.ACI_MAX) + kolyeBoy * .3f)
    val yukseklik get() = pilBoy + menzil + kolyeBoy * .1f
    /** Dururken kolyenin kapladığı kutunun pil ortasına göre üst kenarı ve boyutu. */
    val kolyeUst get() = pilBoy * .46f + zincirBoy
    val kolyeEn get() = kolyeBoy * Kolye.EN_BOY
    val kolyeYuk get() = kolyeBoy

    fun baslat() {
        if (calisiyor) return
        calisiyor = true; son = 0L; Choreographer.getInstance().postFrameCallback(this)
    }

    fun durdur() { calisiyor = false; Choreographer.getInstance().removeFrameCallback(this) }

    override fun doFrame(t: Long) {
        if (!calisiyor) return
        if (bas == 0L) bas = t
        if (son == 0L) son = t
        if (t - son >= kareAraligi) { fizik.ilerle((t - son) / 1e9f); son = t; invalidate() }
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDraw(c: Canvas) {
        kolyeCizer.zincir(c, fizik, ankrajX, asma, 8.5f * dp * (ayar.boy / 84f).coerceIn(.7f, 1.3f))
        kolyeCizer.kolye(c, fizik, ankrajX, asma, kolyeBoy)
        if (pilVar) pil.ciz(c, ankrajX - pilBoy * PilCizer.ORAN / 2, pilY - pilBoy / 2, pilBoy, yuzde, sarj, ayar.tema, (son - bas) / 1e9f)
    }

    private var x0 = 0f; private var t0 = 0L
    /** Sürükle-bırak ve fiske. [kx],[ky]: olay koordinatından görünüme kayma. */
    fun dokunus(e: MotionEvent, kx: Float, ky: Float): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; t0 = e.eventTime }
            MotionEvent.ACTION_MOVE -> fizik.cek(e.x + kx - ankrajX, e.y + ky - asma)
            MotionEvent.ACTION_UP -> if (e.eventTime - t0 < 220) fizik.it(if (e.x >= x0) 1.3f else -1.3f)
        }
        return true
    }
}

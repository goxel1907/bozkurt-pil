package com.goxel.bozkurtpil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class FizikTest {
    private fun kur(hedef: Float, bas: Float = .35f) = Fizik().apply { this.hedef = hedef; kur(80f, 130f, bas) }
    private fun Fizik.genlik(sn: Int): Float { var m = 0f; repeat(sn * 60) { ilerle(1 / 60f); m = maxOf(m, abs(genelAci)) }; return m }

    @Test fun kendiliginden_sallanmaya_devam_eder() {
        val f = kur(.28f, 0f); f.genlik(60)
        val g = f.genlik(10)
        assertTrue("genlik $g", g in .20f..0.36f)
    }

    @Test fun salinim_kapaliyken_durur() {
        val f = kur(0f); f.genlik(60)
        val g = f.genlik(5); assertTrue("genlik $g", g < .03f)
    }

    @Test fun zincir_uzamaz_ve_sinirlar_asilmaz() {
        val f = kur(.28f)
        repeat(3000) { i ->
            if (i % 40 == 0) f.it(if (i % 80 == 0) 3f else -3f)
            f.gx = if (i % 100 < 50) 40f else -40f; f.gy = -9f
            f.ilerle(1 / 60f)
            val boy = (0 until Fizik.N - 1).sumOf { hypot(f.x[it + 1] - f.x[it], f.y[it + 1] - f.y[it]).toDouble() }
            assertTrue("boy $boy", boy in 209.5..210.5)
            assertTrue(abs(f.genelAci) <= Fizik.ACI_MAX + .02f && abs(f.yaw) <= Fizik.Y_MAX)
        }
    }

    @Test fun telefon_egilince_kolye_yercekimini_izler() {
        val f = kur(0f, 0f); f.gx = 5f; f.gy = 8.4f; f.genlik(60)
        assertEquals(.537f, f.genelAci, .05f)
    }

    @Test fun fiske_savurur() {
        val f = kur(0f, 0f); f.genlik(1); f.it(1f)
        val g = f.genlik(2); assertTrue("genlik $g", g > .3f)
    }
}

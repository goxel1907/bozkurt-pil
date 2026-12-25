package com.goxel.bozkurtpil

enum class Metal(val dosya: String) { ALTIN("altin"), GUMUS("gumus") }

/** Pil gövdesi görünümleri. Renkler: gövde üst/alt, çerçeve açık/koyu. */
enum class PilTema(val ad: String, val ust: Int, val alt: Int, val cerceveAcik: Int, val cerceveKoyu: Int, val kurt: Boolean) {
    BAYRAK("Bayrak", 0xFFF0202C.toInt(), 0xFFB0040F.toInt(), 0xFFF6F7FA.toInt(), 0xFF8A8F99.toInt(), false),
    GOKTURK("Göktürk", 0xFF2E8BE6.toInt(), 0xFF07458C.toInt(), 0xFFF1F5FA.toInt(), 0xFF7F8B9B.toInt(), true),
    ALTIN("Altın", 0xFFE9B84F.toInt(), 0xFF9A6613.toInt(), 0xFFFFE7A6.toInt(), 0xFF8A5A10.toInt(), false),
    GECE("Gece Kurdu", 0xFF4A4F5C.toInt(), 0xFF1B1E26.toInt(), 0xFFFFDD8F.toInt(), 0xFF94661C.toInt(), true),
    TURKUAZ("Turkuaz", 0xFF19B8B6.toInt(), 0xFF05696D.toInt(), 0xFFFFE3A0.toInt(), 0xFF94661C.toInt(), false),
}

enum class Kolye(val id: String, val ad: String, val metal: Metal, val pil: PilTema) {
    BAYRAK("bayrak", "Türk Bayrağı", Metal.ALTIN, PilTema.BAYRAK),
    BOZKURT("bozkurt", "Bozkurt", Metal.GUMUS, PilTema.GOKTURK),
    ATATURK("ataturk", "Atatürk", Metal.ALTIN, PilTema.BAYRAK),
    IMZA("imza", "K. Atatürk İmzası", Metal.ALTIN, PilTema.BAYRAK),
    KURT_HILAL("kurt_hilal", "Hilalde Kurt", Metal.ALTIN, PilTema.GECE),
    AYYILDIZ("ayyildiz", "Altın Ay Yıldız", Metal.ALTIN, PilTema.ALTIN),
    MADALYON("madalyon", "Ay Yıldız Madalyon", Metal.ALTIN, PilTema.BAYRAK),
    KURT_BASI("kurt_basi", "Kurt Başı", Metal.ALTIN, PilTema.GECE),
    SONSUZ("sonsuz", "1881 – 193∞", Metal.ALTIN, PilTema.GECE),
    GOKTURK("gokturk", "Göktürkçe “Türk”", Metal.ALTIN, PilTema.GOKTURK),
    KAYI("kayi", "Kayı Boyu", Metal.ALTIN, PilTema.TURKUAZ),
    KILIC("kilic", "Çifte Kılıç", Metal.GUMUS, PilTema.BAYRAK),
    NAZAR("nazar", "Nazar Boncuğu", Metal.ALTIN, PilTema.GOKTURK),
    SELCUKLU("selcuklu", "Selçuklu Yıldızı", Metal.ALTIN, PilTema.TURKUAZ);

    companion object {
        /** Kare tablosu: art/render.py ile aynı olmalı. */
        const val SUTUN = 7
        const val KARE = 21
        const val YAW = 40f
        /** Asma halkasının karedeki yeri ve ağırlık merkezine uzaklığı (kare yüksekliğine oran). */
        const val PIVOT = 0.0448f
        const val KOL = 0.514f
        const val EN_BOY = 416f / 480f
        fun bul(id: String?) = entries.firstOrNull { it.id == id } ?: BAYRAK
    }
}

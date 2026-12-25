# Bozkurt Pil

Android durum çubuğunda sallanan 3B Türk kolyeleri ve temalı pil göstergesi.
Türk bayrağı, bozkurt, Atatürk, K. Atatürk imzası, 1881–193∞, Göktürkçe “Türk”, Kayı boyu, nazar boncuğu ve diğerleri (14 kolye, 5 pil görünümü).

![Kolyeler](art/katalog.png)

## Codemagic ile APK
1. codemagic.io → **Add application** → GitHub → bu depo.
2. **Start new build** → iş akışı: **Bozkurt Pil APK**.
3. Bitince **Artifacts** altından `BozkurtPil-1.0.N.apk` dosyasını telefona indirip kur.

Bütün derlemeler `app/kisisel.keystore` ile imzalanır; yenisi eskisinin üstüne kurulur. Bu anahtar herkese açıktır, Play Store için kullanılmaz.

## Telefonda açma
- **Tam mod:** uygulamada “Erişilebilirlik ayarını aç” → Genel sekmesinin en altı → **İndirilen uygulamalar** → Bozkurt Pil → aç. Android “Kısıtlanmış ayar” derse: Uygulama bilgisi → ⋮ → “Kısıtlanmış ayarlara izin ver”, sonra tekrar dene.
- **Basit mod:** “Diğer uygulamaların üzerinde göster” izni yeter; temalı pil görünmez, kolye sistemin pil simgesinden sarkar.
- Xiaomi/HyperOS: uygulama bilgisinde **Otomatik başlatma**yı aç ve pil tasarrufunu **Kısıtlama yok** yap, “Kullanılmıyorsa uygulama etkinliğini duraklat”ı kapat; yoksa sistem servisi kapatabilir.

## Yapı
- `Fizik.kt` sarkaç (birim testli) · `Cizer.kt` pil/zincir/kolye çizimi · `Sahne.kt` pencereler, pil, sensör · `Servisler.kt` iki çalışma modu · `SarjEkrani.kt` şarj animasyonu
- `art/` kolyelerin Blender kaynağı: `hazirla.py` → `render.py <klasör> still|frames|zincir` → `paketle.py <klasör>` (Python 3.13, `bpy==5.3.1 pillow numpy fonttools brotli svgpathtools`)
- Yeni kolye: `render.py` içine fonksiyon + `ITEMS`, sonra `Kolye.kt` içine satır.

## Kaynaklar
- Kurt silüetleri ve kılıçlar: Lorc / game-icons.net, CC BY 3.0
- 3B kurt modeli: mintdotgg/free-low-poly-models, CC0
- Atatürk portresi (1930’lar) ve imzası: Wikimedia Commons, kamu malı. Yüz değiştirilmedi; yalnız kadraj ve renk tonu.
- Yazı tipleri: Cinzel, Noto Sans Old Turkic (SIL OFL)

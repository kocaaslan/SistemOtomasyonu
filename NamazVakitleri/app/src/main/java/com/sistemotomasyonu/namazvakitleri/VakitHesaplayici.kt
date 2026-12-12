package com.sistemotomasyonu.namazvakitleri

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

enum class Vakit(val ad: String) {
    IMSAK("İmsak"),
    GUNES("Güneş"),
    OGLE("Öğle"),
    IKINDI("İkindi"),
    AKSAM("Akşam"),
    YATSI("Yatsı"),
}

/** Bir günün vakitleri. Hesaplanamayan vakit (kutuplara yakın enlemler) null olur. */
data class GunlukVakitler(
    val tarih: LocalDate,
    val vakitler: Map<Vakit, ZonedDateTime?>,
) {
    operator fun get(v: Vakit): ZonedDateTime? = vakitler[v]
}

/**
 * İnternet gerektirmeyen astronomik namaz vakti hesabı.
 *
 * Varsayılan ayarlar Diyanet İşleri Başkanlığı yöntemine yakındır:
 * imsak 18°, yatsı 17°, ikindi gölge boyu 1 (Şafii/standart) ve temkin süreleri.
 * Resmi takvimle 1-2 dakika fark olabilir.
 */
object VakitHesaplayici {

    data class Ayarlar(
        val imsakAcisi: Double = 18.0,
        val yatsiAcisi: Double = 17.0,
        /** 1.0 = standart (Diyanet), 2.0 = Hanefi ikinci asr. */
        val ikindiGolgeKatsayisi: Double = 1.0,
        /** Dakika cinsinden temkin düzeltmeleri. */
        val temkin: Map<Vakit, Int> = mapOf(
            Vakit.IMSAK to 0,
            Vakit.GUNES to -7,
            Vakit.OGLE to 5,
            Vakit.IKINDI to 4,
            Vakit.AKSAM to 7,
            Vakit.YATSI to 0,
        ),
    )

    private const val GUNES_DOGUS_ACISI = 0.833

    fun hesapla(
        tarih: LocalDate,
        enlem: Double,
        boylam: Double,
        bolge: ZoneId,
        ayarlar: Ayarlar = Ayarlar(),
    ): GunlukVakitler {
        val jd0 = julianGun(tarih) // tarihin 00:00 UT anı

        // Yerel güneş saatine göre ilk tahminler, iki tur iyileştirme.
        val t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val ut = DoubleArray(6) { t[it] - boylam / 15.0 }
            val yeni = doubleArrayOf(
                aciZamani(jd0, ut[0], enlem, ayarlar.imsakAcisi, once = true),
                aciZamani(jd0, ut[1], enlem, GUNES_DOGUS_ACISI, once = true),
                ogleZamani(jd0, ut[2]),
                ikindiZamani(jd0, ut[3], enlem, ayarlar.ikindiGolgeKatsayisi),
                aciZamani(jd0, ut[4], enlem, GUNES_DOGUS_ACISI, once = false),
                aciZamani(jd0, ut[5], enlem, ayarlar.yatsiAcisi, once = false),
            )
            // Sonuçlar yerel ortalama güneş saati; tekrar UT tahminine çevrilecek.
            for (i in 0 until 6) t[i] = yeni[i]
        }

        val gece = tarih.atStartOfDay(ZoneOffset.UTC)
        val sonuc = LinkedHashMap<Vakit, ZonedDateTime?>()
        Vakit.entries.forEachIndexed { i, v ->
            val yerel = t[i]
            if (yerel.isNaN()) {
                sonuc[v] = null
            } else {
                val utSaat = yerel - boylam / 15.0
                val dakika = (utSaat * 60.0 + (ayarlar.temkin[v] ?: 0)).roundToLong()
                sonuc[v] = gece.plusMinutes(dakika).withZoneSameInstant(bolge)
                    .truncatedTo(ChronoUnit.MINUTES)
            }
        }
        return GunlukVakitler(tarih, sonuc)
    }

    // --- Astronomi ---

    private fun julianGun(tarih: LocalDate): Double {
        var y = tarih.year
        var m = tarih.monthValue
        val d = tarih.dayOfMonth
        if (m <= 2) {
            y -= 1; m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private class GunesKonumu(val sapma: Double, val zamanDenklemi: Double)

    /** [utSaat]: UT saati olarak tahmini an. */
    private fun gunesKonumu(jd0: Double, utSaat: Double): GunesKonumu {
        val d = jd0 + utSaat / 24.0 - 2451545.0
        val g = aciDuzelt(357.529 + 0.98560028 * d)
        val q = aciDuzelt(280.459 + 0.98564736 * d)
        val l = aciDuzelt(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val sapma = dasin(dsin(e) * dsin(l))
        val ra = saatDuzelt(datan2(dcos(e) * dsin(l), dcos(l)) / 15.0)
        val eqt = q / 15.0 - ra
        return GunesKonumu(sapma, eqt)
    }

    /** Öğle, yerel ortalama güneş saati olarak. */
    private fun ogleZamani(jd0: Double, utSaat: Double): Double {
        val eqt = gunesKonumu(jd0, utSaat).zamanDenklemi
        return saatDuzelt(12.0 - eqt)
    }

    /** Güneşin ufkun [aci] derece altında olduğu an. */
    private fun aciZamani(jd0: Double, utSaat: Double, enlem: Double, aci: Double, once: Boolean): Double {
        val konum = gunesKonumu(jd0, utSaat)
        val ogle = saatDuzelt(12.0 - konum.zamanDenklemi)
        val pay = -dsin(aci) - dsin(konum.sapma) * dsin(enlem)
        val payda = dcos(konum.sapma) * dcos(enlem)
        val oran = pay / payda
        if (oran < -1.0 || oran > 1.0) return Double.NaN
        val fark = dacos(oran) / 15.0
        return if (once) ogle - fark else ogle + fark
    }

    private fun ikindiZamani(jd0: Double, utSaat: Double, enlem: Double, katsayi: Double): Double {
        val sapma = gunesKonumu(jd0, utSaat).sapma
        // Gölge = katsayı * cisim boyu + öğle gölgesi
        val yukseklik = datan(1.0 / (katsayi + dtan(abs(enlem - sapma))))
        return aciZamani(jd0, utSaat, enlem, -yukseklik, once = false)
    }

    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun dasin(x: Double) = Math.toDegrees(asin(x))
    private fun dacos(x: Double) = Math.toDegrees(acos(x))
    private fun datan(x: Double) = Math.toDegrees(atan(x))
    private fun datan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun aciDuzelt(a: Double) = a - 360.0 * floor(a / 360.0)
    private fun saatDuzelt(h: Double) = h - 24.0 * floor(h / 24.0)
}

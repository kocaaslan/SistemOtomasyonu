package com.sistemotomasyonu.namazvakitleri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

class VakitHesaplayiciTest {
    private val istanbul = ZoneId.of("Europe/Istanbul")

    private fun yakin(beklenen: String, gercek: LocalTime?, tolerans: Long = 3) {
        val b = LocalTime.parse(beklenen)
        val farkDk = abs(java.time.Duration.between(b, gercek!!).toMinutes())
        assertTrue("beklenen $b, hesaplanan $gercek", farkDk <= tolerans)
    }

    @Test
    fun istanbulYazGundonumu() {
        val v = VakitHesaplayici.hesapla(LocalDate.of(2026, 6, 21), 41.01, 28.98, istanbul)
        yakin("03:24", v[Vakit.IMSAK]?.toLocalTime())
        yakin("05:26", v[Vakit.GUNES]?.toLocalTime())
        yakin("13:11", v[Vakit.OGLE]?.toLocalTime())
        yakin("17:11", v[Vakit.IKINDI]?.toLocalTime())
        yakin("20:47", v[Vakit.AKSAM]?.toLocalTime())
        yakin("22:38", v[Vakit.YATSI]?.toLocalTime())
    }

    @Test
    fun vakitlerSiraliDir() {
        for (s in Sehirler.liste) {
            val v = VakitHesaplayici.hesapla(LocalDate.of(2026, 3, 20), s.enlem, s.boylam, istanbul)
            val zamanlar = Vakit.entries.map { v[it]!! }
            assertEquals(s.ad, zamanlar, zamanlar.sortedBy { it.toInstant() })
        }
    }

    @Test
    fun kutupBolgesindeHesaplanamayanVakitNullOlur() {
        val v = VakitHesaplayici.hesapla(LocalDate.of(2026, 6, 21), 69.65, 18.96, ZoneId.of("Europe/Oslo"))
        assertNull(v[Vakit.GUNES])
        assertTrue(v[Vakit.OGLE] != null)
    }
}

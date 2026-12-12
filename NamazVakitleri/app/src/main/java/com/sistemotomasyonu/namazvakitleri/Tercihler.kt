package com.sistemotomasyonu.namazvakitleri

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Seçili konum ve bildirim ayarını saklar. */
class Tercihler(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("namaz_vakitleri", Context.MODE_PRIVATE)

    var konumAdi: String
        get() = sp.getString("konum_adi", "İstanbul")!!
        set(v) = sp.edit().putString("konum_adi", v).apply()

    var enlem: Double
        get() = sp.getString("enlem", "41.01")!!.toDouble()
        set(v) = sp.edit().putString("enlem", v.toString()).apply()

    var boylam: Double
        get() = sp.getString("boylam", "28.98")!!.toDouble()
        set(v) = sp.edit().putString("boylam", v.toString()).apply()

    var saatDilimi: ZoneId
        get() = runCatching { ZoneId.of(sp.getString("saat_dilimi", Sehirler.TURKIYE_SAAT_DILIMI)) }
            .getOrDefault(ZoneId.systemDefault())
        set(v) = sp.edit().putString("saat_dilimi", v.id).apply()

    var bildirimAcik: Boolean
        get() = sp.getBoolean("bildirim", false)
        set(v) = sp.edit().putBoolean("bildirim", v).apply()

    fun konumKaydet(ad: String, enlem: Double, boylam: Double, bolge: ZoneId) {
        konumAdi = ad
        this.enlem = enlem
        this.boylam = boylam
        saatDilimi = bolge
    }

    fun vakitler(tarih: LocalDate): GunlukVakitler =
        VakitHesaplayici.hesapla(tarih, enlem, boylam, saatDilimi)

    /** Şu andan sonraki ilk vakit (bugün yoksa yarın). */
    fun sonrakiVakit(simdi: ZonedDateTime = ZonedDateTime.now(saatDilimi)): Pair<Vakit, ZonedDateTime>? {
        val bugun = simdi.withZoneSameInstant(saatDilimi).toLocalDate()
        for (gun in 0L..2L) {
            val v = vakitler(bugun.plusDays(gun))
            for (vakit in Vakit.entries) {
                val zaman = v[vakit] ?: continue
                if (zaman.isAfter(simdi)) return vakit to zaman
            }
        }
        return null
    }
}

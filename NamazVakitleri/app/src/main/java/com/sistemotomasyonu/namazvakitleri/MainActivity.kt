package com.sistemotomasyonu.namazvakitleri

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.icu.util.IslamicCalendar
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.material.materialswitch.MaterialSwitch
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var tercih: Tercihler
    private lateinit var tvKonum: TextView
    private lateinit var tvTarih: TextView
    private lateinit var tvHicri: TextView
    private lateinit var tvSonraki: TextView
    private lateinit var tvGeriSayim: TextView
    private lateinit var swBildirim: MaterialSwitch
    private val satirlar = LinkedHashMap<Vakit, View>()

    private val handler = Handler(Looper.getMainLooper())
    private val arkaPlan = Executors.newSingleThreadExecutor()
    private val tr = Locale("tr", "TR")
    private val saatFormati = DateTimeFormatter.ofPattern("HH:mm")
    private val tarihFormati = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale("tr", "TR"))
    private var gosterilenGun: java.time.LocalDate? = null

    private val sayac = object : Runnable {
        override fun run() {
            guncelle()
            handler.postDelayed(this, 1000)
        }
    }

    private val konumIzni = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { sonuc ->
        if (sonuc.values.any { it }) konumBul() else mesaj(R.string.konum_izni_yok)
    }

    private val bildirimIzni = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { verildi ->
        if (verildi) bildirimleriAc() else {
            swBildirim.isChecked = false
            mesaj(R.string.bildirim_izni_yok)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tercih = Tercihler(this)

        tvKonum = findViewById(R.id.tvKonum)
        tvTarih = findViewById(R.id.tvTarih)
        tvHicri = findViewById(R.id.tvHicri)
        tvSonraki = findViewById(R.id.tvSonraki)
        tvGeriSayim = findViewById(R.id.tvGeriSayim)
        swBildirim = findViewById(R.id.swBildirim)

        val liste = findViewById<LinearLayout>(R.id.vakitListesi)
        val inflater = LayoutInflater.from(this)
        for (v in Vakit.entries) {
            val satir = inflater.inflate(R.layout.satir_vakit, liste, false)
            satir.findViewById<TextView>(R.id.tvAd).text = v.ad
            liste.addView(satir)
            satirlar[v] = satir
        }

        findViewById<Button>(R.id.btnKonum).setOnClickListener { konumIzniIste() }
        findViewById<Button>(R.id.btnSehir).setOnClickListener { sehirSec() }

        swBildirim.isChecked = tercih.bildirimAcik
        swBildirim.setOnCheckedChangeListener { _, acik ->
            if (acik) bildirimIzniIste() else {
                tercih.bildirimAcik = false
                AlarmPlanlayici.planla(this)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        gosterilenGun = null
        handler.post(sayac)
        if (tercih.bildirimAcik) AlarmPlanlayici.planla(this)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(sayac)
    }

    override fun onDestroy() {
        super.onDestroy()
        arkaPlan.shutdown()
    }

    // --- Ekran ---

    private fun guncelle() {
        val bolge = tercih.saatDilimi
        val simdi = ZonedDateTime.now(bolge)
        val bugun = simdi.toLocalDate()

        if (bugun != gosterilenGun) {
            gosterilenGun = bugun
            tvKonum.text = tercih.konumAdi
            tvTarih.text = simdi.format(tarihFormati)
            tvHicri.text = hicriTarih(simdi)
            val vakitler = tercih.vakitler(bugun)
            for ((v, satir) in satirlar) {
                satir.findViewById<TextView>(R.id.tvSaat).text =
                    vakitler[v]?.format(saatFormati) ?: "--:--"
            }
        }

        val sonraki = tercih.sonrakiVakit(simdi)
        if (sonraki == null) {
            tvSonraki.text = ""
            tvGeriSayim.text = "--:--:--"
        } else {
            val (vakit, zaman) = sonraki
            tvSonraki.text = getString(R.string.sonraki_vakit, vakit.ad)
            val kalan = Duration.between(simdi, zaman).seconds.coerceAtLeast(0)
            tvGeriSayim.text = String.format(
                tr, "%02d:%02d:%02d", kalan / 3600, (kalan % 3600) / 60, kalan % 60,
            )
        }

        // İçinde bulunulan vakti vurgula.
        val vakitler = tercih.vakitler(bugun)
        val simdikiVakit = Vakit.entries.lastOrNull { v ->
            vakitler[v]?.let { !it.isAfter(simdi) } ?: false
        } ?: Vakit.YATSI
        for ((v, satir) in satirlar) {
            satir.isActivated = v == simdikiVakit
        }
    }

    private fun hicriTarih(simdi: ZonedDateTime): String {
        val takvim = IslamicCalendar(android.icu.util.ULocale("tr_TR"))
        takvim.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        takvim.timeInMillis = simdi.toInstant().toEpochMilli()
        val aylar = resources.getStringArray(R.array.hicri_aylar)
        val gun = takvim.get(android.icu.util.Calendar.DAY_OF_MONTH)
        val ay = aylar[takvim.get(android.icu.util.Calendar.MONTH)]
        val yil = takvim.get(android.icu.util.Calendar.YEAR)
        return "$gun $ay $yil"
    }

    // --- Konum ---

    private fun sehirSec() {
        val adlar = Sehirler.liste.map { it.ad }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.sehir_sec)
            .setItems(adlar) { _, i ->
                val s = Sehirler.liste[i]
                tercih.konumKaydet(s.ad, s.enlem, s.boylam, ZoneId.of(Sehirler.TURKIYE_SAAT_DILIMI))
                konumDegisti()
            }
            .show()
    }

    private fun konumIzniIste() {
        val izinler = arrayOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        if (izinler.any { izinVar(it) }) konumBul() else konumIzni.launch(izinler)
    }

    @SuppressLint("MissingPermission")
    private fun konumBul() {
        val lm = getSystemService(LocationManager::class.java)
        if (!LocationManagerCompat.isLocationEnabled(lm)) {
            mesaj(R.string.konum_kapali)
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }
        val saglayici = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> LocationManager.GPS_PROVIDER
        }
        mesaj(R.string.konum_araniyor)
        LocationManagerCompat.getCurrentLocation(
            lm, saglayici, null as CancellationSignal?, ContextCompat.getMainExecutor(this),
        ) { konum ->
            val bulunan = konum ?: sonBilinenKonum(lm)
            if (bulunan == null) mesaj(R.string.konum_bulunamadi) else konumKullan(bulunan)
        }
    }

    @SuppressLint("MissingPermission")
    private fun sonBilinenKonum(lm: LocationManager): Location? =
        lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

    private fun konumKullan(konum: Location) {
        val enlem = konum.latitude
        val boylam = konum.longitude
        arkaPlan.execute {
            val ad = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(this, tr).getFromLocation(enlem, boylam, 1)?.firstOrNull()?.let {
                    listOfNotNull(it.subAdminArea, it.adminArea).distinct().joinToString(", ")
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: String.format(Locale.US, "%.3f, %.3f", enlem, boylam)
            runOnUiThread {
                tercih.konumKaydet(ad, enlem, boylam, ZoneId.systemDefault())
                konumDegisti()
            }
        }
    }

    private fun konumDegisti() {
        gosterilenGun = null
        guncelle()
        if (tercih.bildirimAcik) AlarmPlanlayici.planla(this)
    }

    // --- Bildirim ---

    private fun bildirimIzniIste() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !izinVar(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            bildirimIzni.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            bildirimleriAc()
        }
    }

    private fun bildirimleriAc() {
        tercih.bildirimAcik = true
        Bildirim.kanalOlustur(this)
        AlarmPlanlayici.planla(this)
        if (!AlarmPlanlayici.kesinAlarmIzniVar(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlertDialog.Builder(this)
                .setTitle(R.string.kesin_alarm_baslik)
                .setMessage(R.string.kesin_alarm_mesaj)
                .setPositiveButton(R.string.ayarlara_git) { _, _ ->
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(Uri.parse("package:$packageName")),
                    )
                }
                .setNegativeButton(R.string.simdi_degil, null)
                .show()
        } else {
            mesaj(R.string.bildirim_acildi)
        }
    }

    private fun izinVar(izin: String) =
        ContextCompat.checkSelfPermission(this, izin) == PackageManager.PERMISSION_GRANTED

    private fun mesaj(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
}

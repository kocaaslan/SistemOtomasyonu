package com.sistemotomasyonu.namazvakitleri

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Bir sonraki vakit için alarm kurar; her alarmda bir sonrakini yeniden kurar. */
object AlarmPlanlayici {
    private const val ISTEK_KODU = 1001
    const val EKSTRA_VAKIT = "vakit"
    const val EKSTRA_SAAT = "saat"

    fun planla(context: Context) {
        val tercih = Tercihler(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(context, null, null)
        am.cancel(pi)
        if (!tercih.bildirimAcik) return

        // Alarm biraz geç tetiklense bile aynı vakti tekrar kurmamak için 30 sn pay.
        val simdi = ZonedDateTime.now(tercih.saatDilimi).plusSeconds(30)
        val (vakit, zaman) = tercih.sonrakiVakit(simdi) ?: return
        val saat = zaman.format(DateTimeFormatter.ofPattern("HH:mm"))
        val hedef = pendingIntent(context, vakit, saat)
        val ms = zaman.toInstant().toEpochMilli()

        if (kesinAlarmIzniVar(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, hedef)
        } else {
            // İzin yoksa birkaç dakika gecikebilir.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, hedef)
        }
    }

    fun kesinAlarmIzniVar(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun pendingIntent(context: Context, vakit: Vakit?, saat: String?): PendingIntent {
        val intent = Intent(context, VakitAlarmReceiver::class.java)
        if (vakit != null) intent.putExtra(EKSTRA_VAKIT, vakit.name)
        if (saat != null) intent.putExtra(EKSTRA_SAAT, saat)
        return PendingIntent.getBroadcast(
            context, ISTEK_KODU, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

object Bildirim {
    private const val KANAL_ID = "vakit_bildirimleri"

    fun kanalOlustur(context: Context) {
        val kanal = NotificationChannel(
            KANAL_ID,
            context.getString(R.string.kanal_adi),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.kanal_aciklama) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(kanal)
    }

    @SuppressLint("MissingPermission") // İzin aşağıda kontrol ediliyor.
    fun goster(context: Context, vakit: Vakit, saat: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        kanalOlustur(context)
        val ac = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val metin = if (vakit == Vakit.GUNES) {
            context.getString(R.string.bildirim_gunes, saat)
        } else {
            context.getString(R.string.bildirim_metin, vakit.ad, saat)
        }
        val bildirim = NotificationCompat.Builder(context, KANAL_ID)
            .setSmallIcon(R.drawable.ic_hilal)
            .setContentTitle(context.getString(R.string.bildirim_baslik, vakit.ad))
            .setContentText(metin)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(ac)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(vakit.ordinal, bildirim)
    }
}

class VakitAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val vakit = intent.getStringExtra(AlarmPlanlayici.EKSTRA_VAKIT)
            ?.let { ad -> Vakit.entries.firstOrNull { it.name == ad } }
        val saat = intent.getStringExtra(AlarmPlanlayici.EKSTRA_SAAT) ?: ""
        if (vakit != null && Tercihler(context).bildirimAcik) {
            Bildirim.goster(context, vakit, saat)
        }
        AlarmPlanlayici.planla(context)
    }
}

/** Yeniden başlatma, saat/saat dilimi değişimi ve güncelleme sonrası alarmı yeniler. */
class SistemOlayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmPlanlayici.planla(context)
    }
}

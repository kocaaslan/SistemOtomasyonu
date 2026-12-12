# Namaz Vakitleri (Android)

İnternet gerektirmeden namaz vakitlerini hesaplayan Android uygulaması (Kotlin).

## Özellikler

- İmsak, Güneş, Öğle, İkindi, Akşam, Yatsı vakitleri
- Sonraki vakte kalan süre (canlı geri sayım), içinde bulunulan vakit vurgulu
- Miladi ve Hicri tarih
- GPS/ağ ile konum bulma veya 81 il listesinden şehir seçme
- Vakit girince bildirim (telefon yeniden başlasa da devam eder)
- Açık/koyu tema

## Hesaplama yöntemi

`VakitHesaplayici.kt` güneşin konumunu astronomik formüllerle hesaplar.
Varsayılanlar Diyanet yöntemine yakındır:

| Ayar | Değer |
|------|-------|
| İmsak açısı | 18° |
| Yatsı açısı | 17° |
| İkindi | gölge boyu 1 (standart) |
| Temkin (dk) | Güneş −7, Öğle +5, İkindi +4, Akşam +7 |

Resmi Diyanet takvimiyle 1-2 dakika fark olabilir. Ayarlar `VakitHesaplayici.Ayarlar` içinden değiştirilebilir.

## Derleme

Gereken: Android Studio (Ladybug veya üstü) ya da Android SDK 35 + JDK 17.

```bash
cd NamazVakitleri
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # hesaplama testleri
```

Android Studio'da `NamazVakitleri` klasörünü açıp ▶ Run ile telefona yükleyebilirsiniz.

## Dosyalar

| Dosya | Görev |
|-------|-------|
| `VakitHesaplayici.kt` | Astronomik vakit hesabı |
| `Sehirler.kt` | 81 il koordinatları |
| `Tercihler.kt` | Konum/ayar kaydı, sonraki vakit |
| `MainActivity.kt` | Ana ekran, konum, izinler |
| `AlarmPlanlayici.kt` | Alarm kurma, bildirim, alıcılar |

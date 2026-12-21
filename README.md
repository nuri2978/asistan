# Cüzdanım

Kişisel ödeme, fatura, taksit ve kredi takip uygulaması (Android).

Arayüz ve hesaplama mantığı `app/src/main/assets/index.html` içindedir ve Android `WebView`
içinde çalışır. Veriler cihazda (WebView `localStorage`) tutulur; internet gerekmez.
Yedek alma/yükleme Android'in dosya seçicisi üzerinden yapılır.

## APK derleme

GitHub Actions → "APK Derle" iş akışı debug APK üretir (artifact: `cuzdanim-debug-apk`).
Yerelde: `gradle assembleDebug`.

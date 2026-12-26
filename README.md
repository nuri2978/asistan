# Asistan

Kişisel planlayıcı uygulaması (Android / Kotlin / Jetpack Compose). Zamanla yeni modüllerle genişletilecek.
Tüm veriler sadece telefonda saklanır; internet izni yoktur.

## Modüller

### Alınacaklar (v0.3)
Market listesi değil; kısa ve uzun vadeli alım planı:

- **Haftalık / Aylık / Uzun vadeli** sekmeler
- Her kalem için tahmini fiyat, adet, kategori, öncelik, not
- **Tekrarlayan kalemler**: her hafta/ay yeniden listeye gelir (aidat, abonelik, düzenli ihtiyaç)
- **Tahmini bütçe**: her dönem için bütçe girilir; harcanan + alınacak toplamı bütçeyle karşılaştırılır, aşımda uyarır
- "Alındı" işaretlerken ödenen gerçek tutar sorulur → **Harcamalar** ekranında aylık toplam ve kategori dağılımı

## Mimari

```
MainActivity (alt menü: Ana Sayfa · Alınacaklar · Harcamalar)
  └─ PlanViewModel            (ui/plan)   → dönem özetleri (bütçe, harcanan, alınacak)
       ├─ PlanRepository      (data)      → Room: PlanItem, Purchase
       └─ BudgetStore         (data)      → dönem bütçeleri (SharedPreferences)
```

## İndirme

Her push'ta GitHub Actions debug APK derler:
https://github.com/nuri2978/asistan/releases/latest/download/asistan-debug.apk

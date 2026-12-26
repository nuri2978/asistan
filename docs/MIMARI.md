# Mimari notları

## Veri modeli

- `PlanItem`: ad, not, kategori, dönem (WEEKLY/MONTHLY/LONG_TERM), öncelik, tahmini birim fiyat, adet,
  `recurring`, `boughtPeriodKey`.
- `Purchase`: "alındı" işaretlenince oluşan harcama kaydı (ödenen tutar, tarih, dönem anahtarı).
- Dönem anahtarı: hafta için `2026-W52`, ay için `2026-12`, uzun vade için `all`.
  Tekrarlayan bir kalem, `boughtPeriodKey` bugünkü anahtara eşitse "alındı" sayılır; yeni dönemde
  kendiliğinden "alınmadı"ya döner (sıfırlama işi gerekmez).
- Tek seferlik bir kalem önceki bir dönemde alındıysa listeden kalkar, harcama geçmişinde kalır.

## Bütçe hesabı (dönem başına)

- Harcanan = bu dönem anahtarına ait `Purchase` toplamı
- Alınacak = listede görünen, alınmamış kalemlerin tahmini toplamı
- Beklenen = Harcanan + Alınacak; Kalan = Bütçe − Beklenen

## Yeni modül eklemek

1. `data/` altına entity + DAO, `AppDatabase` sürümünü artır ve **Migration** yaz (veri kaybı olmasın).
2. `AppGraph`'a repository ekle.
3. `MainActivity` içindeki `Tab` enum'una sekme ekle.

# Mimari Notları

## 1. Model

| Model | Boyut (Q4_K_M) | RAM | Not |
|---|---|---|---|
| Qwen3 1.7B | ~1.1 GB | 4 GB+ | Hızlı, Türkçe orta |
| Qwen3 4B | ~2.5 GB | 8 GB+ | Önerilen denge |
| Gemma 3n E4B | ~3 GB | 8 GB+ | Türkçe iyi |

Model ilk açılışta Hugging Face'ten indirilir (anahtarsız) ve uygulama dizininde tutulur.

## 2. Araç çağırma

Sistem prompt'u modele şu formatı öğretir:

```
<tool>search: sorgu metni</tool>
```

`ToolRouter` bu etiketi yakalar, aramayı çalıştırır, sonuçları
`<tool_result>...</tool_result>` olarak sohbete ekler ve modeli tekrar çalıştırır.

## 3. Web arama (API key'siz)

1. **SearXNG** — `http://<pc-ip>:8080/search?q=...&format=json`
   (PC'de Docker ile; dışarıdan erişim için Tailscale)
2. **DuckDuckGo HTML** — `https://html.duckduckgo.com/html/?q=...` parse edilir (kırılgan)
3. **Wikipedia** — `https://tr.wikipedia.org/w/api.php?action=query&list=search...`

Sonuç sayfalarının metni Jsoup ile çekilip kısaltılır, modele bağlam olarak verilir.

## 4. Raporlama

- Her sohbet `Conversation` + `Message` tablolarında
- Rapor: seçilen tarih aralığındaki mesajlar modele parça parça özetletilir (map-reduce)
- Çıktı: Markdown, PDF (`android.graphics.pdf.PdfDocument`)

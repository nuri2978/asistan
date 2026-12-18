# Offline AI Asistan

Telefonda çalışan, API key gerektirmeyen kişisel yapay zeka asistanı (Android / Kotlin / Jetpack Compose).

## Özellikler (hedef)

- **On-device LLM** — llama.cpp ile GGUF model (Qwen3 / Gemma 3n, Q4), internetsiz sohbet
- **API key'siz web arama** — SearXNG (kendi PC'nde), DuckDuckGo HTML veya Wikipedia API
- **Araç kullanımı** — model gerekirse `search(...)` çağırır, sonuçları okuyup özetler
- **Sohbet kayıt ve raporlama** — Room/SQLite; günlük/haftalık özet, Markdown/PDF dışa aktarım
- **Gizlilik** — sohbetler cihazdan çıkmaz (arama sorguları hariç)

## Mimari

```
UI (Compose)
  └─ ChatViewModel
       ├─ LlmEngine        (llm/)     → llama.cpp JNI, GGUF model
       ├─ ToolRouter       (llm/)     → model çıktısındaki araç çağrılarını yakalar
       ├─ SearchProvider   (search/)  → SearXNG | DuckDuckGo | Wikipedia
       ├─ ChatRepository   (data/)    → Room: Conversation, Message
       └─ ReportGenerator  (report/)  → özet + Markdown/PDF
```

## Yol haritası

- [x] Proje iskeleti
- [ ] llama.cpp Android JNI entegrasyonu + model indirme ekranı
- [ ] Sohbet ekranı (streaming token)
- [ ] Room veritabanı
- [ ] Web arama sağlayıcıları + araç çağırma
- [ ] Raporlama ve dışa aktarım
- [ ] Ayarlar (model seçimi, SearXNG adresi, sıcaklık vb.)

## Gereksinimler

- Android 10+ (API 29), 8 GB+ RAM önerilir
- Android Studio (Ladybug veya üstü), NDK + CMake

Ayrıntılar: [docs/MIMARI.md](docs/MIMARI.md)

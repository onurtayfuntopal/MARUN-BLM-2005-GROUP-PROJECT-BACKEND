# Proje Dokümantasyonu

| Doküman | İçerik |
| --- | --- |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Kararlar, katmanlar, roller, veri modeli, OOP tasarımı |
| [Faz 0 — Kurulum](phases/00-setup.md) | Maven, bağımlılıklar, Docker Compose, paket yapısı |
| [Faz 1 — Veritabanı](phases/01-database.md) | Tablolar, kısıtlar, indeksler, migration sırası |
| [Faz 2 — Domain ve Persistence](phases/02-domain-persistence.md) | Entity'ler, durum makinesi, repository sorguları |
| [Faz 3 — Görsel Depolama](phases/03-storage.md) | MinIO, `FileStorage`, yükleme kuralları |
| [Faz 4 — Kimlik ve Yetkilendirme](phases/04-security.md) | Hesap, token, rol ve kapsam kontrolü |
| [Faz 5 — Business](phases/05-business.md) | Servisler, fiyatlandırma, rezervasyon, ödeme |
| [Faz 6 — REST API](phases/06-api.md) | Endpoint'ler, DTO, hata biçimi, güvenlik filtresi |
| [Faz 7 — Next.js Arayüzü](phases/07-ui.md) | Oturum, rol bazlı ekranlar, sayfalar, API tipleri |
| [Demo senaryosu](DEMO.md) | Sunumda örnek veriyle her rolün akışı |

## Faz Bağımlılıkları

```mermaid
flowchart LR
    F0["0 Kurulum"] --> F1["1 Veritabanı"]
    F1 --> F2["2 Domain"]
    F2 --> F3["3 Depolama"]
    F2 --> F4["4 Yetkilendirme"]
    F3 --> F5["5 Business"]
    F4 --> F5
    F5 --> F6["6 REST API"]
    F6 --> F7["7 Next.js"]
```

**Durum:** Faz 0–7 tamamlandı. Sunum için adım adım senaryo: [DEMO.md](DEMO.md).

Faz 3 ve 4 paralel yürüyebilir. Faz 7, Faz 6'nın kimlik ve arama endpoint'leri hazır olunca başlayıp onunla birlikte ilerleyebilir. Faz 5'teki fiyatlandırma motoru da Faz 2 biter bitmez başlayabilir.

## Çalışma Kuralları

- Bir faz, "Bitti sayılması için" listesindeki her madde sağlanınca biter.
- Her faz kendi branch'inde ve PR'ında ilerler; testleri aynı PR'dadır.
- Yeni bir karar alınırsa önce ilgili doküman güncellenir.

## Gereksinimlerin Fazlara Dağılımı

| Gereksinim | Faz | Not |
| --- | --- | --- |
| FR-01 Otel/oda ekleme, tekrar engeli | 1, 2, 5 | Tekrar engeli veritabanı kısıtına da taşınır |
| FR-02 Şehre göre otel arama | 2, 5 | |
| FR-03, FR-04 Müsaitlik ve çakışma | 1, 2, 5 | |
| FR-05 Doluluk oranı | 2, 5 | |
| FR-06 Durum geçişleri | 2 | `NO_SHOW` eklenir |
| FR-07 Rezervasyon geçmişi | 2, 5 | |
| FR-08 Dinamik fiyat | 5 | Sorumlu: Mehmet Ali Kayık |
| FR-09 – FR-11 Arama, rezervasyon, misafir | 5 | Sorumlu: Koray Çiftçi |
| FR-12 Verilerin saklanması | 1, 2 | Bellek yerine PostgreSQL |
| FR-13 Arayüz ve örnek veri | 2, 7 | Örnek veri Faz 2'de; konsol menüsünün yerini Next.js arayüzü alır |

Faz 3, 4, 6 ve 7 için sorumlular henüz belirlenmedi.

## Planlarken Eklenen Varsayımlar

Önceki taslakta yoktu, boşlukları doldurmak için eklendi. Ekip itiraz etmezse geçerlidir.

| Konu | Varsayım |
| --- | --- |
| 48 saatten geç iptal ve `NO_SHOW` | İlk gecenin ücreti kesilir, kalanı iade edilir |
| Ödeme zamanı | Tutarın tamamı onay sırasında ödenir |
| Para birimi | Yalnızca TRY |
| Saat dilimi | Tüm oteller için `Europe/Istanbul` |
| Birden fazla indirim | Çarpanlar sırayla uygulanır |
| Konaklama sınırı | En fazla 30 gece, en fazla 365 gün sonrası |
| Görsel sınırı | Dosya başına 5 MB, otel ve oda tipi başına 10 görsel |
| Aynı türde otel ve zincir fiyat kuralı | Otel kuralı zincir kuralını ezer |

## İlk Sürümün Kapsamı Dışında

Gerçek ödeme, e-posta/SMS gönderimi, şifremi unuttum akışı, tek rezervasyonda birden fazla oda, çoklu para birimi, housekeeping, kampanya kodları.

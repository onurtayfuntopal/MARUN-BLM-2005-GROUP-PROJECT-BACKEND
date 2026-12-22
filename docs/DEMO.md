# Demo Senaryosu

Sunumda örnek veriyle her rolün ana akışı. Yaklaşık 10 dakika.

## Hazırlık

Arayüz reposu bu reponun yanına klonlanmış olmalı (bkz. README). Backend klasöründe:

```powershell
docker compose --profile app up -d --build
```

Arayüz: <http://localhost:3000>. Örnek veri `dev` profilinde otomatik yüklenir: iki zincir (Lale Otelleri, Martı Resort), dört otel (İstanbul, Bursa, İzmir, Bodrum), her otelde beş oda tipi ve on oda.

| Rol | E-posta | Şifre |
| --- | --- | --- |
| Süper admin | `admin@marun.test` | `Hotel.2026` |
| Zincir admini (Lale) | `lale.admin@marun.test` | `Hotel.2026` |
| Otel müdürü (Lale Taksim) | `taksim.mudur@marun.test` | `Hotel.2026` |
| Resepsiyon (Lale Taksim) | `taksim.resepsiyon@marun.test` | `Hotel.2026` |
| Müşteri | `musteri@marun.test` | `Hotel.2026` |

Bu şifreler yalnızca geliştirme verisi içindir. Sunumdan önce arayüz reposunda `npm run e2e` ile akışların çalıştığı doğrulanabilir.

## 1. Müşteri: arama → fiyat dökümü → rezervasyon → ödeme

1. Ana sayfada şehir **İstanbul**, bir ay sonrası için 3 gece, 2 kişi seçip **Ara**.
2. Sonuçlarda **Fiyat dökümü ve rezervasyon**. Gece gece taban fiyat, sezon ve doluluk çarpanları, indirimler ve toplam görünür. Haziran–Ağustos tarihleri sezon artışını gösterir.
3. **Rezervasyon için giriş yapın** → `musteri@marun.test` ile giriş; aynı sayfaya dönülür. **Rezervasyon yap**.
4. Rezervasyon sayfası: **Ödeme bekliyor**, 15 dakikalık geri sayım.
5. Önce **Reddedilen ödeme** → Türkçe hata mesajı, rezervasyon beklemede kalır. Sonra **Başarılı ödeme** → **Onaylandı**. Ödeme listesinde iki kayıt görünür.
6. **Rezervasyonlarım** listesi. İptal kuralı anlatılır: girişe 48 saatten fazla varsa tam iade.

## 2. Resepsiyon: kapıdan gelen misafir

1. `taksim.resepsiyon@marun.test` ile giriş → panel.
2. **Yeni rezervasyon** → yeni misafir kaydı → bugün giriş, yarın çıkış → **Müsaitliği göster** → **Rezervasyon yap**.
3. **Ödemeyi al** → **Onaylandı**.
4. **Bugün** sayfasında misafir "Gelecekler" listesinde → **Check-in** → "Oteldekiler" → rezervasyonda **Check-out**.
5. **Misafirler** sayfasında e-postayla arama ve rezervasyon geçmişi.

## 3. Otel müdürü: oda, bakım, personel

1. `taksim.mudur@marun.test` ile giriş → **Lale Taksim**.
2. **Odalar**: yeni oda ekle, **Bakıma al** / **Kullanıma aç**.
3. **Görseller**: bir otel görseli yükle, kapak yap.
4. **Personel**: yeni resepsiyon hesabı aç. Geçici şifre yalnızca bir kez gösterilir; bu hesapla girişte önce şifre değiştirme istenir.

## 4. Zincir admini: fiyat kuralları ve raporlar

1. `lale.admin@marun.test` ile giriş → **Lale Otelleri**.
2. **Fiyat kuralları**: zincirin sezon, doluluk, erken rezervasyon, uzun konaklama ve sadakat kuralları. Yeni bir kural ekleyip müşteri tarafında aynı arama tekrarlandığında fiyat dökümünün değiştiği gösterilir.
3. **Raporlar**: gece gece doluluk ve ay bazında gelir (1. ve 2. adımdaki ödemeler görünür).

## 5. Süper admin: yeni zincir

1. `admin@marun.test` ile giriş → **Yönetim**.
2. Yeni zincir oluştur (varsayılan fiyat kuralları kopyalanır), bu zincire zincir admini hesabı aç.

## 6. Güvenlik (kısa)

- Müşteri hesabıyla `/panel` adresine gidildiğinde "Bu sayfaya erişiminiz yok".
- Tarayıcı geliştirici araçlarında `document.cookie` oturum token'larını göstermez (HttpOnly).
- Swagger: <http://localhost:8080/swagger-ui.html>.

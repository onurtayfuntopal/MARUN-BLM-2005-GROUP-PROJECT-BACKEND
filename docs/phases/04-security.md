# Faz 4 — Kimlik ve Yetkilendirme

**Amaç:** Kullanıcının kim olduğunu ve hangi veriye erişebileceğini belirleyen çekirdek.
**Önkoşul:** [Faz 2](02-domain-persistence.md)

Bu faz HTTP'den bağımsızdır. Endpoint'ler ve güvenlik filtresi [Faz 6](06-api.md)'dadır.

## Bileşenler

| Bileşen | Görev |
| --- | --- |
| `AccountService` | Müşteri kaydı, personel hesabı açma, devre dışı bırakma, şifre değiştirme |
| `AuthService` | Giriş, token yenileme, çıkış |
| `TokenService` | Access token üretme ve doğrulama |
| `RoleAssignmentService` | Rol verme ve geri alma |
| `AccessPolicy` | "Bu kullanıcı bu kaynakta bu işlemi yapabilir mi?" |
| `CurrentUser` | İstekteki kullanıcı ve güncel rol atamaları |

## Token Kuralları

| Konu | Karar |
| --- | --- |
| Access token | JWT, 15 dakika; içinde yalnızca kullanıcı kimliği ve süre bilgisi |
| Refresh token | Rastgele değer, 7 gün; veritabanında yalnızca hash'i |
| Yenileme | Her kullanımda eskisi iptal edilir, yenisi verilir |
| Tekrar kullanım | İptal edilmiş token gelirse kullanıcının tüm oturumları kapatılır |
| Roller | Her istekte veritabanından okunur; geri alınan yetki hemen düşer |

## Hesap Kuralları

- Şifre en az 8 karakter, BCrypt ile saklanır.
- Herkese açık kayıt yalnızca `CUSTOMER` oluşturur; istekten gelen rol bilgisi dikkate alınmaz.
- Personel hesabı geçici şifreyle açılır, ilk girişte değiştirmek zorunludur.
- İlk `SUPER_ADMIN`, sistemde hiç yoksa ortam değişkenlerinden oluşturulur.
- Son aktif `SUPER_ADMIN` devre dışı bırakılamaz.
- Hatalı girişte e-postanın kayıtlı olup olmadığı belli edilmez.
- 15 dakikada 5 hatalı denemeden sonra giriş geçici olarak engellenir.
- Hesap devre dışı kalınca veya şifre değişince tüm refresh token'lar iptal edilir.

## Kim Kime Rol Verebilir

| Veren | Verebildiği roller | Sınır |
| --- | --- | --- |
| `SUPER_ADMIN` | Tüm personel rolleri | Yok |
| `CHAIN_ADMIN` | `HOTEL_MANAGER`, `RECEPTIONIST` | Kendi zincirinin otelleri |
| `HOTEL_MANAGER` | `RECEPTIONIST` | Atandığı oteller |

## Yetki Matrisi

Z: kendi zinciri, O: atandığı otel, K: kendi kaydı, –: yetki yok

| İşlem | SUPER_ADMIN | CHAIN_ADMIN | HOTEL_MANAGER | RECEPTIONIST | CUSTOMER |
| --- | --- | --- | --- | --- | --- |
| Zincir oluşturma | ✅ | – | – | – | – |
| Zincir bilgisini düzenleme | ✅ | Z | – | – | – |
| Otel oluşturma | ✅ | Z | – | – | – |
| Otel bilgisi, oda, oda tipi, görsel | ✅ | Z | O | – | – |
| Odayı bakıma alma | ✅ | Z | O | O | – |
| Zincir fiyat kuralı | ✅ | Z | – | – | – |
| Otel fiyat kuralı | ✅ | Z | O | – | – |
| Misafir kaydı ve arama | ✅ | Z | O | O | – |
| Rezervasyon oluşturma, değiştirme, iptal | ✅ | Z | O | O | K |
| Check-in, check-out, no-show | ✅ | Z | O | O | – |
| Otel raporu | ✅ | Z | O | – | – |
| Zincir raporu | ✅ | Z | – | – | – |

Otel ve müsaitlik araması herkese açıktır. Otel personeli, zincirin misafir kayıtlarını arayabilir ama yalnızca kendi otelindeki rezervasyonları görür.

## Kontrolün Yeri

- Her servis metodu işe başlamadan `AccessPolicy`'yi çağırır. Endpoint'teki rol kontrolü ek önlemdir, yerine geçmez.
- Liste sorguları kapsamla filtrelenir; sonuç sonradan ayıklanmaz.
- Rolü uygun olmayan kullanıcı `403`, kapsamı dışındaki kayda erişen `404` alır. Böylece kaydın varlığı sızmaz.

## Bitti Sayılması İçin

- [ ] Yetki matrisinin her hücresi parametreli testle doğrulanıyor
- [ ] A otelinin müdürü B otelinin verisini okuyamıyor ve değiştiremiyor
- [ ] Rolü geri alınan kullanıcı, token'ı geçerliyken bile işlem yapamıyor
- [ ] Tekrar kullanılan refresh token tüm oturumları kapatıyor
- [ ] Şifre ve token değerleri loglarda görünmüyor

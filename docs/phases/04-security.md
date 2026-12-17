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

### Kodda Karşılıkları

| Paket | Sınıflar |
| --- | --- |
| `security` | `TokenService`, `PasswordPolicy`, `LoginAttemptLimiter`, `AccessPolicy`, `Permission`, `Target`, `Visibility`, `CurrentUser`, `Grant`, `CurrentUserLoader`, `SecurityProperties` |
| `service` | `AuthService`, `AccountService`, `RoleAssignmentService`, `SuperAdminInitializer` |

- `Permission` yetki matrisinin satırlarıdır; her izin hangi rollere açık olduğunu ve hangi düzeyde (sistem, zincir, otel) kontrol edildiğini bilir.
- `Target`, kontrol edilen kaydın zinciri, oteli ve (rezervasyonda) sahibidir. Servis kaydı okuduktan sonra oluşturur.
- `Visibility`, liste sorgularının filtresidir: tümü, zincirler, oteller veya yalnızca kendi kayıtları.
- `Grant`, bir rol atamasıdır. Otel rollerinde otelin zinciri de tutulur; böylece otel personelinin zincir düzeyindeki misafir kayıtlarına erişimi kontrol edilir.
- `security` paketi `service` ve `web` paketlerine bağımlı değildir (ArchUnit).
- Servisler şu anki zamanı `Clock` bean'inden alır (`config.TimeConfig`).

## Token Kuralları

| Konu | Karar |
| --- | --- |
| Access token | JWT, 15 dakika; içinde yalnızca kullanıcı kimliği ve süre bilgisi |
| Refresh token | Rastgele değer, 7 gün; veritabanında yalnızca hash'i |
| Yenileme | Her kullanımda eskisi iptal edilir, yenisi verilir |
| Tekrar kullanım | İptal edilmiş token gelirse kullanıcının tüm oturumları kapatılır |
| Roller | Her istekte veritabanından okunur; geri alınan yetki hemen düşer |
| İmza | HS256, `JWT_SECRET` (en az 32 karakter). Yayıncı `marun-hotel`. Süre bitiminden sonraki ilk saniyeden itibaren geçersiz |
| Refresh hash | SHA-256. Token 256 bit rastgele olduğu için tuz gerekmez ve hash ile arama yapılabilir |
| Çıkış | Yalnızca o oturumu kapatır. Kapatılmış token tekrar gelirse o da çalınma sayılır |
| Eş zamanlılık | Yenilemede token satırı kilitlenir; aynı token'la iki istek gelirse ikincisi tekrar kullanım sayılır |

## Hesap Kuralları

- Şifre en az 8 karakter, BCrypt ile saklanır.
- Herkese açık kayıt yalnızca `CUSTOMER` oluşturur; istekten gelen rol bilgisi dikkate alınmaz.
- Personel hesabı geçici şifreyle açılır, ilk girişte değiştirmek zorunludur.
- İlk `SUPER_ADMIN`, sistemde hiç yoksa ortam değişkenlerinden oluşturulur.
- Son aktif `SUPER_ADMIN` devre dışı bırakılamaz.
- Hatalı girişte e-postanın kayıtlı olup olmadığı belli edilmez.
- 15 dakikada 5 hatalı denemeden sonra giriş geçici olarak engellenir. Sayaç istemci adresine göredir (Faz 6'da IP); e-postaya göre engellemek başkasının hesabını kilitlemeye imkân verirdi. Sayaçlar bellektedir; uygulama birden çok kopya çalışırsa ortak bir depoya taşınmalıdır.
- Kayıtlı olmayan e-postada da BCrypt karşılaştırması yapılır; yanıt süresi e-postanın varlığını ele vermez.
- Şifre en fazla 72 bayt olabilir; BCrypt'in kullanmadığı kısım sessizce kesilmesin diye uzun şifre reddedilir.
- Personel hesabı rolüyle birlikte açılır. Rolü verebilen hesabı da açabilir; geçici şifre 12 karakterdir ve yalnızca açılış yanıtında bir kez gösterilir.
- Hesabı devre dışı bırakma ve yeniden açma yalnızca `SUPER_ADMIN`'dedir.
- E-posta büyük/küçük harf duyarsızdır; aynı e-postayla ikinci hesap açılamaz (`EMAIL_TAKEN`).
- Hesap devre dışı kalınca veya şifre değişince tüm refresh token'lar iptal edilir.

## Kim Kime Rol Verebilir

| Veren | Verebildiği roller | Sınır |
| --- | --- | --- |
| `SUPER_ADMIN` | Tüm personel rolleri | Yok |
| `CHAIN_ADMIN` | `HOTEL_MANAGER`, `RECEPTIONIST` | Kendi zincirinin otelleri |
| `HOTEL_MANAGER` | `RECEPTIONIST` | Atandığı oteller |

Rolü geri alma da aynı kurallara tabidir. `CUSTOMER` rolü yalnızca kayıtla verilir. Aynı rol iki kez verilirse mevcut atama döner. Son aktif süper adminin rolü geri alınamaz (`LAST_SUPER_ADMIN`).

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

- [x] Yetki matrisinin her hücresi parametreli testle doğrulanıyor
- [x] A otelinin müdürü B otelinin verisini okuyamıyor ve değiştiremiyor
- [x] Rolü geri alınan kullanıcı, token'ı geçerliyken bile işlem yapamıyor
- [x] Tekrar kullanılan refresh token tüm oturumları kapatıyor
- [x] Şifre ve token değerleri loglarda görünmüyor

## Hata Kodları

| Kod | Ne zaman |
| --- | --- |
| `UNAUTHENTICATED` | Hatalı giriş, geçersiz veya süresi dolmuş token, devre dışı hesap |
| `FORBIDDEN` | Rol işleme uygun değil |
| `NOT_FOUND` | Rol uygun ama kayıt kapsam dışında (veya gerçekten yok) |
| `TOO_MANY_ATTEMPTS` | Hatalı giriş sınırı aşıldı |
| `EMAIL_TAKEN` | E-posta başka bir hesapta kayıtlı |
| `LAST_SUPER_ADMIN` | Son aktif süper admin devre dışı bırakılamaz, rolü geri alınamaz |

## Geliştirme Hesapları

Yalnızca `dev` profilinde, örnek veriyle (`R__dev_seed.sql`) eklenir. Hepsinin şifresi `Hotel.2026`'dır.

| E-posta | Rol | Kapsam |
| --- | --- | --- |
| `admin@marun.test` | `SUPER_ADMIN` | – |
| `lale.admin@marun.test` | `CHAIN_ADMIN` | Lale Otelleri |
| `marti.admin@marun.test` | `CHAIN_ADMIN` | Martı Resort |
| `taksim.mudur@marun.test` | `HOTEL_MANAGER` | Lale Taksim |
| `taksim.resepsiyon@marun.test` | `RECEPTIONIST` | Lale Taksim |
| `musteri@marun.test` | `CUSTOMER` | – |

## Testler

| Test sınıfı | Kapsam |
| --- | --- |
| `AccessPolicyTests` | Matrisin 60 hücresi (12 işlem × 5 rol), kapsam içi ve dışı; rol verme tablosu; birden çok rol; liste kapsamı |
| `TokenServiceTests` | Token süresi, değiştirilmiş veya başka anahtarla imzalanmış token, refresh hash'i |
| `LoginAttemptLimiterTests` | 15 dakikada 5 deneme, sıfırlama, eski kayıtların atılması |
| `AuthServiceTests` | Kayıt, giriş, aynı hata mesajı, deneme sınırı, token yenileme ve tekrar kullanım, çıkış, şifre değişikliği, geçici şifre, devre dışı hesap, loglarda gizli değer olmaması |
| `RoleAssignmentServiceTests` | Zincir yöneticisi → müdür → resepsiyon zinciri, başka otele erişememe, rol geri alınınca yetkinin hemen düşmesi, son süper admin, ilk süper adminin oluşturulması |
| `MediaServiceTests` | Görsel değiştirme yetkisi: başka otelin müdürü 404, resepsiyon 403 |

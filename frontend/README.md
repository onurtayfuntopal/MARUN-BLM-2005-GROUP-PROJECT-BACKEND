# MARUN Otel — Next.js Arayüzü

Java API'nin önündeki Next.js 16 arayüzü (BFF). Tasarım ve kararlar: [docs/phases/07-ui.md](../docs/phases/07-ui.md).

## Geliştirme

Backend `http://localhost:8080` adresinde çalışırken (IDE'den veya `docker compose --profile app up -d backend`):

```powershell
Copy-Item .env.example .env.local
npm install
npm run dev
```

Arayüz: <http://localhost:3000>. Örnek hesaplar: [docs/DEMO.md](../docs/DEMO.md).

## Komutlar

| Komut | İş |
| --- | --- |
| `npm run lint` | ESLint |
| `npm run typecheck` | Route tipleri üretilir, TypeScript kontrolü |
| `npm run build` | Üretim derlemesi (`.next/standalone`) |
| `npm run api:types` | Çalışan backend'in `/v3/api-docs` dokümanından `src/lib/api/schema.d.ts` üretir; dosya commit edilir |
| `npm run e2e` | Playwright uçtan uca testleri |

## Uçtan uca testler

Bütün sistem Docker'da ayaktayken çalışır; örnek verideki hesapları kullanır ve rastgele adlarla yeni kayıtlar oluşturur.

```powershell
docker compose --profile app up -d --build
npx playwright install chromium
npm run e2e
```

Başka bir adrese karşı: `$env:E2E_BASE_URL = "http://localhost:3100"; npm run e2e`.

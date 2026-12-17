import { addDays, todayInTurkey } from "@/lib/format";

export type SearchValues = { city?: string; checkIn?: string; checkOut?: string; guests?: string };

/** Otel arama formu; sonuçlar adres çubuğunda kalır (paylaşılabilir). */
export function SearchForm({ values, action = "/oteller", hideCity }: { values: SearchValues; action?: string; hideCity?: boolean }) {
  const today = todayInTurkey();
  const checkIn = values.checkIn ?? addDays(today, 7);
  const checkOut = values.checkOut ?? addDays(checkIn, 2);
  return (
    <form action={action} method="get" className="card grid gap-3 sm:grid-cols-[2fr_1fr_1fr_100px_auto] sm:items-end" data-testid="search-form">
      {hideCity ? (
        <input type="hidden" name="sehir" value={values.city ?? ""} />
      ) : (
        <label className="field">
          <span className="field-label">Şehir</span>
          <input name="sehir" defaultValue={values.city} required placeholder="ör. İzmir" className="input" />
        </label>
      )}
      <label className="field">
        <span className="field-label">Giriş</span>
        <input name="giris" type="date" defaultValue={checkIn} min={today} required className="input" />
      </label>
      <label className="field">
        <span className="field-label">Çıkış</span>
        <input name="cikis" type="date" defaultValue={checkOut} min={addDays(today, 1)} required className="input" />
      </label>
      <label className="field">
        <span className="field-label">Kişi</span>
        <input name="kisi" type="number" min={1} max={20} defaultValue={values.guests ?? "2"} required className="input" />
      </label>
      <button type="submit" className="btn btn-primary">
        {hideCity ? "Fiyatları göster" : "Ara"}
      </button>
    </form>
  );
}

/** Adresteki Türkçe sorgu adlarını okur. */
export function readSearch(params: Record<string, string | string[] | undefined>): SearchValues {
  const one = (v: string | string[] | undefined) => (typeof v === "string" && v !== "" ? v : undefined);
  return { city: one(params.sehir), checkIn: one(params.giris), checkOut: one(params.cikis), guests: one(params.kisi) };
}

export function searchQuery(v: SearchValues): string {
  const q = new URLSearchParams();
  if (v.city) q.set("sehir", v.city);
  if (v.checkIn) q.set("giris", v.checkIn);
  if (v.checkOut) q.set("cikis", v.checkOut);
  if (v.guests) q.set("kisi", v.guests);
  return q.toString();
}

import Link from "next/link";
import { Empty, Notice, PageTitle } from "@/components/ui";
import { readSearch, SearchForm, searchQuery } from "@/components/search-form";
import { ApiError, api, call, type Schemas } from "@/lib/api/client";
import { errorMessage } from "@/lib/errors";
import { formatMoney, nightsBetween } from "@/lib/format";
import { schemas } from "@/lib/schemas";

export const metadata = { title: "Oteller" };

type Offer = Schemas["Offer"];

export default async function HotelsPage({ searchParams }: PageProps<"/oteller">) {
  const values = readSearch(await searchParams);
  if (!values.city) {
    return (
      <>
        <PageTitle title="Otel ara" />
        <SearchForm values={values} />
      </>
    );
  }

  const parsed = schemas.search.safeParse({ ...values, guests: values.guests ?? "1" });
  let offers: Offer[] | null = null;
  let hotels: Schemas["HotelView"][] = [];
  let problem: string | null = null;
  try {
    const client = await api();
    if (parsed.success) {
      const { city, checkIn, checkOut, guests } = parsed.data;
      offers = await call(client.GET("/api/v1/availability", { params: { query: { city, checkIn, checkOut, guests } } }));
    } else {
      if (values.checkIn || values.checkOut) problem = parsed.error.issues.map((i) => i.message).join(" ");
      hotels = await call(client.GET("/api/v1/hotels", { params: { query: { city: values.city } } }));
    }
  } catch (error) {
    if (!(error instanceof ApiError)) throw error;
    problem = errorMessage(error.code, error.detail);
  }

  const byHotel = new Map<string, { hotel: Offer["hotel"]; offers: Offer[] }>();
  for (const offer of offers ?? []) {
    const entry = byHotel.get(offer.hotel.id) ?? { hotel: offer.hotel, offers: [] };
    entry.offers.push(offer);
    byHotel.set(offer.hotel.id, entry);
  }
  const query = searchQuery(values);

  return (
    <div className="space-y-6">
      <PageTitle title={`${values.city} otelleri`} />
      <SearchForm values={values} />
      {problem && <Notice kind="error">{problem}</Notice>}

      {offers !== null &&
        (byHotel.size === 0 ? (
          <Empty>Bu tarihlerde müsait oda bulunamadı. Başka tarihler deneyin.</Empty>
        ) : (
          <ul className="space-y-4" data-testid="offers">
            {[...byHotel.values()].map(({ hotel, offers }) => (
              <li key={hotel.id} className="card">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <h2 className="text-lg font-semibold">
                    <Link href={`/oteller/${hotel.id}?${query}`}>{hotel.name}</Link>
                  </h2>
                  <span className="text-sm text-slate-500">
                    {"★".repeat(hotel.starRating)} · {hotel.chainName} · {hotel.address}
                  </span>
                </div>
                <table className="table mt-3">
                  <thead>
                    <tr>
                      <th>Oda tipi</th>
                      <th>Kapasite</th>
                      <th>Boş oda</th>
                      <th className="text-right">Toplam ({nightsBetween(values.checkIn!, values.checkOut!)} gece)</th>
                    </tr>
                  </thead>
                  <tbody>
                    {offers.map((o) => (
                      <tr key={o.roomType.id}>
                        <td>{o.roomType.name}</td>
                        <td>{o.roomType.capacity} kişi</td>
                        <td>{o.freeRooms}</td>
                        <td className="text-right font-semibold">{formatMoney(o.quote.total)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                <Link href={`/oteller/${hotel.id}?${query}`} className="btn btn-primary mt-3">
                  Fiyat dökümü ve rezervasyon
                </Link>
              </li>
            ))}
          </ul>
        ))}

      {offers === null &&
        (hotels.length === 0 ? (
          !problem && <Empty>Bu şehirde otel bulunamadı.</Empty>
        ) : (
          <ul className="grid gap-4 sm:grid-cols-2">
            {hotels.map((h) => (
              <li key={h.id} className="card">
                <h2 className="font-semibold">
                  <Link href={`/oteller/${h.id}`}>{h.name}</Link>
                </h2>
                <p className="text-sm text-slate-500">
                  {"★".repeat(h.starRating)} · {h.chainName} · {h.address}
                </p>
              </li>
            ))}
          </ul>
        ))}
    </div>
  );
}

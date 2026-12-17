import Link from "next/link";
import { redirect } from "next/navigation";
import { HotelPicker } from "@/components/hotel-picker";
import { Card, Empty, Notice, PageTitle, Pagination, StatusBadge } from "@/components/ui";
import { ApiError, api, call, load } from "@/lib/api/client";
import { errorMessage } from "@/lib/errors";
import { addDays, formatDate, formatMoney, todayInTurkey } from "@/lib/format";
import { panelContext, selectHotel } from "@/lib/panel";

export const metadata = { title: "Rezervasyonlar" };

const DATE = /^\d{4}-\d{2}-\d{2}$/;

export default async function HotelReservations({ searchParams }: PageProps<"/panel/rezervasyonlar">) {
  const params = await searchParams;
  const context = await panelContext();
  const client = await api();

  // Koda göre arama: bulunan rezervasyona gider.
  const code = typeof params.kod === "string" ? params.kod.trim().toUpperCase() : "";
  let codeProblem: string | null = null;
  if (code) {
    try {
      const found = await call(client.GET("/api/v1/reservations/by-code/{code}", { params: { path: { code } } }));
      redirect(`/panel/rezervasyonlar/${found.id}`);
    } catch (error) {
      if (!(error instanceof ApiError)) throw error;
      codeProblem = errorMessage(error.code, error.detail);
    }
  }

  const hotel = selectHotel(context, params.otel);
  if (!hotel) return <Empty>Resepsiyon işlemi yapabileceğiniz bir otel yok.</Empty>;
  const today = todayInTurkey();
  const from = typeof params.from === "string" && DATE.test(params.from) ? params.from : addDays(today, -7);
  const to = typeof params.to === "string" && DATE.test(params.to) ? params.to : addDays(today, 30);
  const page = Math.max(0, Number(params.sayfa ?? 0) || 0);
  const result = await load(
    client.GET("/api/v1/reservations", { params: { query: { hotelId: hotel.id, from, to, page, size: 20 } } }),
  );

  return (
    <div className="space-y-6">
      <PageTitle title={`${hotel.name} rezervasyonları`}>
        <Link href={`/panel/rezervasyonlar/yeni?otel=${hotel.id}`} className="btn btn-primary">
          Yeni rezervasyon
        </Link>
      </PageTitle>
      <Card>
        <div className="flex flex-wrap items-end gap-6">
          <HotelPicker hotels={context.hotels} selected={hotel.id} action="/panel/rezervasyonlar" extra={{ from, to }} />
          <form action="/panel/rezervasyonlar" method="get" className="flex flex-wrap items-end gap-2">
            <input type="hidden" name="otel" value={hotel.id} />
            <label className="field">
              <span className="field-label">Konaklama başlangıcı</span>
              <input type="date" name="from" defaultValue={from} className="input" />
            </label>
            <label className="field">
              <span className="field-label">bitişi</span>
              <input type="date" name="to" defaultValue={to} className="input" />
            </label>
            <button type="submit" className="btn btn-secondary">
              Filtrele
            </button>
          </form>
          <form action="/panel/rezervasyonlar" method="get" className="flex items-end gap-2">
            <label className="field">
              <span className="field-label">Rezervasyon kodu</span>
              <input name="kod" defaultValue={code} className="input font-mono" placeholder="ör. MRN-7K2Q9X" />
            </label>
            <button type="submit" className="btn btn-secondary">
              Bul
            </button>
          </form>
        </div>
        {codeProblem && (
          <div className="mt-3">
            <Notice kind="error">{codeProblem}</Notice>
          </div>
        )}
      </Card>
      <Card>
        {result.content.length === 0 ? (
          <Empty>Bu aralıkta rezervasyon yok.</Empty>
        ) : (
          <table className="table" data-testid="hotel-reservations">
            <thead>
              <tr>
                <th>Kod</th>
                <th>Misafir</th>
                <th>Oda</th>
                <th>Tarihler</th>
                <th>Durum</th>
                <th className="text-right">Toplam</th>
              </tr>
            </thead>
            <tbody>
              {result.content.map((r) => (
                <tr key={r.id}>
                  <td className="font-mono">
                    <Link href={`/panel/rezervasyonlar/${r.id}`}>{r.code}</Link>
                  </td>
                  <td>{r.guestName}</td>
                  <td>
                    {r.roomNumber ?? "—"}
                    <div className="text-xs text-slate-500">{r.roomTypeName}</div>
                  </td>
                  <td>
                    {formatDate(r.checkIn)} – {formatDate(r.checkOut)}
                  </td>
                  <td>
                    <StatusBadge status={r.status} />
                  </td>
                  <td className="text-right">{formatMoney(r.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
        <Pagination
          page={result.page}
          totalPages={result.totalPages}
          href={(p) => `/panel/rezervasyonlar?otel=${hotel.id}&from=${from}&to=${to}&sayfa=${p}`}
        />
      </Card>
    </div>
  );
}

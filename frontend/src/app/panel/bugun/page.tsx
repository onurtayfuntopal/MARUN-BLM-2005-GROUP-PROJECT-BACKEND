import Link from "next/link";
import { HotelPicker } from "@/components/hotel-picker";
import { FrontDeskButtons } from "@/components/staff-actions";
import { Card, Empty, PageTitle, StatusBadge } from "@/components/ui";
import { api, load, type Schemas } from "@/lib/api/client";
import { addDays, formatDate, todayInTurkey } from "@/lib/format";
import { panelContext, selectHotel } from "@/lib/panel";

export const metadata = { title: "Bugün" };

export default async function TodayPage({ searchParams }: PageProps<"/panel/bugun">) {
  const params = await searchParams;
  const context = await panelContext();
  const hotel = selectHotel(context, params.otel);
  if (!hotel) return <Empty>Resepsiyon işlemi yapabileceğiniz bir otel yok.</Empty>;
  const date = typeof params.tarih === "string" && /^\d{4}-\d{2}-\d{2}$/.test(params.tarih) ? params.tarih : todayInTurkey();
  const list = await load(
    (await api()).GET("/api/v1/admin/reports/daily", { params: { query: { hotelId: hotel.id, date } } }),
  );

  return (
    <div className="space-y-6">
      <PageTitle title={`${hotel.name} · ${formatDate(date)}`}>
        <div className="flex flex-wrap items-end gap-3">
          <HotelPicker hotels={context.hotels} selected={hotel.id} action="/panel/bugun" extra={{ tarih: date }} />
          <div className="flex gap-2 text-sm">
            <Link href={`/panel/bugun?otel=${hotel.id}&tarih=${addDays(date, -1)}`}>← Önceki gün</Link>
            <Link href={`/panel/bugun?otel=${hotel.id}`}>Bugün</Link>
            <Link href={`/panel/bugun?otel=${hotel.id}&tarih=${addDays(date, 1)}`}>Sonraki gün →</Link>
          </div>
        </div>
      </PageTitle>
      <List title="Gelecekler" testId="arrivals" items={list.arrivals} />
      <List title="Ayrılacaklar" testId="departures" items={list.departures} />
      <List title="Oteldekiler" testId="in-house" items={list.inHouse} />
    </div>
  );
}

function List({ title, items, testId }: { title: string; items: Schemas["ReservationView"][]; testId: string }) {
  return (
    <Card title={`${title} (${items.length})`}>
      {items.length === 0 ? (
        <Empty>Kayıt yok.</Empty>
      ) : (
        <table className="table" data-testid={testId}>
          <thead>
            <tr>
              <th>Kod</th>
              <th>Misafir</th>
              <th>Oda</th>
              <th>Tarihler</th>
              <th>Durum</th>
              <th>İşlem</th>
            </tr>
          </thead>
          <tbody>
            {items.map((r) => (
              <tr key={r.id}>
                <td className="font-mono">
                  <Link href={`/panel/rezervasyonlar/${r.id}`}>{r.code}</Link>
                </td>
                <td>
                  {r.guestName}
                  <div className="text-xs text-slate-500">{r.guestCount} kişi</div>
                </td>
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
                <td>
                  <FrontDeskButtons reservation={r} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </Card>
  );
}

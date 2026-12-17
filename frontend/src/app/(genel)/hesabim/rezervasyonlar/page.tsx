import Link from "next/link";
import { Empty, PageTitle, Pagination, StatusBadge } from "@/components/ui";
import { api, load } from "@/lib/api/client";
import { formatDate, formatMoney } from "@/lib/format";

export const metadata = { title: "Rezervasyonlarım" };

export default async function MyReservations({ searchParams }: PageProps<"/hesabim/rezervasyonlar">) {
  const { sayfa } = await searchParams;
  const page = Math.max(0, Number(sayfa ?? 0) || 0);
  const result = await load(
    (await api()).GET("/api/v1/reservations", { params: { query: { page, size: 10, sort: ["stay.checkIn,desc"] } } }),
  );
  return (
    <div>
      <PageTitle title="Rezervasyonlarım" />
      {result.content.length === 0 ? (
        <Empty>
          Henüz rezervasyonunuz yok. <Link href="/">Otel arayın</Link>.
        </Empty>
      ) : (
        <div className="card overflow-x-auto p-0">
          <table className="table" data-testid="my-reservations">
            <thead>
              <tr>
                <th>Kod</th>
                <th>Otel</th>
                <th>Tarihler</th>
                <th>Durum</th>
                <th className="text-right">Toplam</th>
              </tr>
            </thead>
            <tbody>
              {result.content.map((r) => (
                <tr key={r.id}>
                  <td className="font-mono">
                    <Link href={`/rezervasyon/${r.id}`}>{r.code}</Link>
                  </td>
                  <td>
                    {r.hotelName}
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
        </div>
      )}
      <Pagination page={result.page} totalPages={result.totalPages} href={(p) => `/hesabim/rezervasyonlar?sayfa=${p}`} />
    </div>
  );
}

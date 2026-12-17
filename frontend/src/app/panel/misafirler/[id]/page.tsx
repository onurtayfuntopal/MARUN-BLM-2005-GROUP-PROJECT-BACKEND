import Link from "next/link";
import { Card, Empty, PageTitle, Pagination, StatusBadge } from "@/components/ui";
import { api, load } from "@/lib/api/client";
import { formatDate, formatMoney } from "@/lib/format";

export const metadata = { title: "Misafir geçmişi" };

export default async function GuestHistory({ params, searchParams }: PageProps<"/panel/misafirler/[id]">) {
  const { id } = await params;
  const { sayfa } = await searchParams;
  const page = Math.max(0, Number(sayfa ?? 0) || 0);
  const result = await load(
    (await api()).GET("/api/v1/admin/guests/{id}/reservations", {
      params: { path: { id }, query: { page, size: 20, sort: ["stay.checkIn,desc"] } },
    }),
  );
  return (
    <div className="space-y-6">
      <PageTitle title={`Rezervasyon geçmişi${result.content[0] ? ` · ${result.content[0].guestName}` : ""}`} />
      <Card>
        {result.content.length === 0 ? (
          <Empty>Rezervasyon yok.</Empty>
        ) : (
          <table className="table">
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
                    <Link href={`/panel/rezervasyonlar/${r.id}`}>{r.code}</Link>
                  </td>
                  <td>{r.hotelName}</td>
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
        <Pagination page={result.page} totalPages={result.totalPages} href={(p) => `/panel/misafirler/${id}?sayfa=${p}`} />
      </Card>
    </div>
  );
}

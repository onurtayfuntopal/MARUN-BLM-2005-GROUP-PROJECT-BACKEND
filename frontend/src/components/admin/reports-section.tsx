import { Card, Empty, Notice } from "@/components/ui";
import { ApiError, api, call, type Schemas } from "@/lib/api/client";
import { errorMessage } from "@/lib/errors";
import { formatMoney, formatShortDate, todayInTurkey } from "@/lib/format";

const DATE = /^\d{4}-\d{2}-\d{2}$/;
const MONTH = /^\d{4}-\d{2}$/;

type Params = Record<string, string | string[] | undefined>;

/** Doluluk (gece gece) ve gelir (otel ve ay bazında) raporları. */
export async function ReportsSection({ scope, params, path }: { scope: { hotelId: string } | { chainId: string }; params: Params; path: string }) {
  const today = todayInTurkey();
  const monthStart = `${today.slice(0, 7)}-01`;
  const nextMonth = new Date(`${monthStart}T00:00:00Z`);
  nextMonth.setUTCMonth(nextMonth.getUTCMonth() + 1);
  const from = typeof params.from === "string" && DATE.test(params.from) ? params.from : monthStart;
  const to = typeof params.to === "string" && DATE.test(params.to) ? params.to : nextMonth.toISOString().slice(0, 10);
  const year = today.slice(0, 4);
  const fromMonth = typeof params.ay1 === "string" && MONTH.test(params.ay1) ? params.ay1 : `${year}-01`;
  const toMonth = typeof params.ay2 === "string" && MONTH.test(params.ay2) ? params.ay2 : `${year}-12`;

  const client = await api();
  let occupancy: Schemas["OccupancyNight"][] = [];
  let revenue: Schemas["RevenueLine"][] = [];
  let problem: string | null = null;
  try {
    [occupancy, revenue] = await Promise.all([
      call(client.GET("/api/v1/admin/reports/occupancy", { params: { query: { ...scope, from, to } } })),
      call(client.GET("/api/v1/admin/reports/revenue", { params: { query: { ...scope, from: fromMonth, to: toMonth } } })),
    ]);
  } catch (error) {
    if (!(error instanceof ApiError)) throw error;
    problem = errorMessage(error.code, error.detail);
  }

  const occupied = occupancy.reduce((s, n) => s + n.occupiedRooms, 0);
  const sellable = occupancy.reduce((s, n) => s + n.sellableRooms, 0);
  const totals = revenue.reduce(
    (s, l) => ({ charged: s.charged + Number(l.charged), refunded: s.refunded + Number(l.refunded), net: s.net + Number(l.net) }),
    { charged: 0, refunded: 0, net: 0 },
  );

  return (
    <div className="space-y-6">
      <form action={path} method="get" className="card flex flex-wrap items-end gap-3">
        <label className="field">
          <span className="field-label">Doluluk: başlangıç</span>
          <input type="date" name="from" defaultValue={from} className="input" />
        </label>
        <label className="field">
          <span className="field-label">bitiş (hariç)</span>
          <input type="date" name="to" defaultValue={to} className="input" />
        </label>
        <label className="field">
          <span className="field-label">Gelir: ilk ay</span>
          <input type="month" name="ay1" defaultValue={fromMonth} className="input" />
        </label>
        <label className="field">
          <span className="field-label">son ay</span>
          <input type="month" name="ay2" defaultValue={toMonth} className="input" />
        </label>
        <button type="submit" className="btn btn-secondary">
          Göster
        </button>
      </form>
      {problem && <Notice kind="error">{problem}</Notice>}

      <Card title={`Doluluk${sellable ? ` · ortalama %${Math.round((occupied / sellable) * 100)}` : ""}`}>
        {occupancy.length === 0 ? (
          <Empty>Veri yok.</Empty>
        ) : (
          <div className="max-h-96 overflow-y-auto">
            <table className="table" data-testid="occupancy">
              <thead>
                <tr>
                  <th>Gece</th>
                  <th>Dolu / satılabilir</th>
                  <th className="w-1/2">Doluluk</th>
                </tr>
              </thead>
              <tbody>
                {occupancy.map((n) => (
                  <tr key={n.night}>
                    <td>{formatShortDate(n.night)}</td>
                    <td>
                      {n.occupiedRooms} / {n.sellableRooms}
                    </td>
                    <td>
                      <div className="flex items-center gap-2">
                        <div className="h-2 flex-1 rounded bg-slate-100" aria-hidden="true">
                          <div className="h-2 rounded bg-teal-600" style={{ width: `${Math.min(100, n.percent)}%` }} />
                        </div>
                        <span className="w-10 text-right">%{n.percent}</span>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card title="Gelir (tahsilat − iade)">
        {revenue.length === 0 ? (
          <Empty>Bu aylarda ödeme yok.</Empty>
        ) : (
          <table className="table" data-testid="revenue">
            <thead>
              <tr>
                <th>Ay</th>
                <th>Otel</th>
                <th className="text-right">Tahsilat</th>
                <th className="text-right">İade</th>
                <th className="text-right">Net</th>
              </tr>
            </thead>
            <tbody>
              {revenue.map((l) => (
                <tr key={`${l.hotelId}-${l.month}`}>
                  <td>{l.month}</td>
                  <td>{l.hotelName}</td>
                  <td className="text-right">{formatMoney(l.charged)}</td>
                  <td className="text-right">{formatMoney(l.refunded)}</td>
                  <td className="text-right font-medium">{formatMoney(l.net)}</td>
                </tr>
              ))}
              <tr className="font-semibold">
                <td colSpan={2}>Toplam</td>
                <td className="text-right">{formatMoney(totals.charged.toFixed(2))}</td>
                <td className="text-right">{formatMoney(totals.refunded.toFixed(2))}</td>
                <td className="text-right">{formatMoney(totals.net.toFixed(2))}</td>
              </tr>
            </tbody>
          </table>
        )}
      </Card>
    </div>
  );
}

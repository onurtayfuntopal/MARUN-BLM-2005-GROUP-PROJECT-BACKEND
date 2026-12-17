import type { Schemas } from "@/lib/api/client";
import { formatMoney, formatMultiplier, formatShortDate, RULE_LABELS } from "@/lib/format";

type Night = Schemas["ReservationNight"];
type Adjustment = Schemas["ReservationAdjustment"];

/** Gece gece taban fiyat ve çarpanlar, ara toplam, sırayla uygulanan indirimler ve toplam. */
export function PriceBreakdown({
  nights,
  subtotal,
  adjustments,
  total,
}: {
  nights: Night[];
  subtotal: string;
  adjustments: Adjustment[];
  total: string;
}) {
  return (
    <div className="text-sm" data-testid="price-breakdown">
      <table className="table">
        <thead>
          <tr>
            <th>Gece</th>
            <th>Taban</th>
            <th>Sezon</th>
            <th>Doluluk</th>
            <th className="text-right">Fiyat</th>
          </tr>
        </thead>
        <tbody>
          {nights.map((n) => (
            <tr key={n.nightDate}>
              <td>{formatShortDate(n.nightDate)}</td>
              <td>{formatMoney(n.basePrice)}</td>
              <td>{Number(n.seasonMultiplier) === 1 ? "—" : formatMultiplier(n.seasonMultiplier)}</td>
              <td>{Number(n.occupancyMultiplier) === 1 ? "—" : formatMultiplier(n.occupancyMultiplier)}</td>
              <td className="text-right">{formatMoney(n.price)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <dl className="mt-3 space-y-1">
        <div className="flex justify-between">
          <dt>Ara toplam</dt>
          <dd>{formatMoney(subtotal)}</dd>
        </div>
        {adjustments.map((a) => (
          <div key={a.ruleType} className="flex justify-between text-emerald-800">
            <dt>
              {RULE_LABELS[a.ruleType] ?? a.ruleType} ({formatMultiplier(a.multiplier)})
            </dt>
            <dd>{formatMoney(a.amount)}</dd>
          </div>
        ))}
        <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-semibold">
          <dt>Toplam</dt>
          <dd data-testid="price-total">{formatMoney(total)}</dd>
        </div>
      </dl>
    </div>
  );
}

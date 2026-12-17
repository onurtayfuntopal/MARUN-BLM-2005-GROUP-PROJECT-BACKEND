import type { Schemas } from "@/lib/api/client";
import { formatDate, formatInstant, formatMoney, nightsBetween, PAYMENT_LABELS, STATUS_LABELS } from "@/lib/format";
import { Countdown } from "./countdown";
import { PriceBreakdown } from "./price";
import { Card, StatusBadge } from "./ui";

type Reservation = Schemas["ReservationView"];
type Payment = Schemas["PaymentView"];

export function ReservationSummary({ reservation: r }: { reservation: Reservation }) {
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-sm text-slate-500">Rezervasyon kodu</p>
          <p className="font-mono text-xl font-semibold" data-testid="reservation-code">
            {r.code}
          </p>
        </div>
        <div data-testid="reservation-status">
          <StatusBadge status={r.status} />
        </div>
      </div>
      <dl className="mt-4 grid grid-cols-2 gap-x-6 gap-y-2 text-sm sm:grid-cols-3">
        <Item label="Otel" value={r.hotelName} />
        <Item label="Oda tipi" value={r.roomTypeName} />
        <Item label="Oda" value={r.roomNumber ?? "—"} />
        <Item label="Giriş" value={formatDate(r.checkIn)} />
        <Item label="Çıkış" value={formatDate(r.checkOut)} />
        <Item label="Gece / kişi" value={`${nightsBetween(r.checkIn, r.checkOut)} gece, ${r.guestCount} kişi`} />
        <Item label="Misafir" value={r.guestName} />
        <Item label="Toplam" value={formatMoney(r.total)} />
        <Item label="Ödenen (net)" value={formatMoney(r.paid)} />
        {r.actualCheckInAt && <Item label="Gerçek giriş" value={formatInstant(r.actualCheckInAt)} />}
        {r.actualCheckOutAt && <Item label="Gerçek çıkış" value={formatInstant(r.actualCheckOutAt)} />}
      </dl>
      {(r.status === "CANCELLED" || r.status === "NO_SHOW") && (
        <p className="alert alert-info mt-4" data-testid="cancellation-note">
          {r.status === "CANCELLED" ? "Rezervasyon iptal edildi." : "Misafir gelmedi olarak işaretlendi."} Kesinti ve
          iadeler aşağıdaki ödeme listesinde görünür; ödenen net tutar {formatMoney(r.paid)}.
        </p>
      )}
      {r.status === "PENDING" && r.holdExpiresAt && (
        <p className="alert alert-warning mt-4">
          Oda sizin için tutuluyor. Ödeme için kalan süre: <Countdown until={r.holdExpiresAt} />. Süre dolarsa
          rezervasyon iptal edilir.
        </p>
      )}
    </Card>
  );
}

function Item({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-slate-500">{label}</dt>
      <dd className="font-medium">{value}</dd>
    </div>
  );
}

export function ReservationPrice({ reservation: r }: { reservation: Reservation }) {
  return (
    <Card title="Fiyat dökümü">
      <PriceBreakdown nights={r.nights} subtotal={r.subtotal} adjustments={r.adjustments} total={r.total} />
    </Card>
  );
}

export function ReservationHistory({ reservation: r, payments }: { reservation: Reservation; payments: Payment[] }) {
  return (
    <Card title="Geçmiş">
      <ol className="space-y-1 text-sm">
        {r.history.map((h, i) => (
          <li key={i}>
            <span className="text-slate-500">{formatInstant(h.changedAt)}</span> —{" "}
            {h.from ? `${STATUS_LABELS[h.from]} → ` : ""}
            {STATUS_LABELS[h.to]}
            {h.note ? ` (${h.note})` : ""}
          </li>
        ))}
      </ol>
      {payments.length > 0 && (
        <>
          <h3 className="mt-4 mb-2 font-medium">Ödemeler</h3>
          <table className="table" data-testid="payments">
            <thead>
              <tr>
                <th>Zaman</th>
                <th>Tür</th>
                <th>Durum</th>
                <th className="text-right">Tutar</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>{formatInstant(p.createdAt)}</td>
                  <td>{PAYMENT_LABELS[p.type]}</td>
                  <td>{PAYMENT_LABELS[p.status]}</td>
                  <td className="text-right">{formatMoney(p.amount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
    </Card>
  );
}

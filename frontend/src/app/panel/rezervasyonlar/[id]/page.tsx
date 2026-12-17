import { randomUUID } from "node:crypto";
import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { ReservationHistory, ReservationPrice, ReservationSummary } from "@/components/reservation-view";
import { FrontDeskButtons } from "@/components/staff-actions";
import { Card, Field } from "@/components/ui";
import { cancelReservation, changeRoom, pay } from "@/lib/actions/reservations";
import { api, load } from "@/lib/api/client";

export const metadata = { title: "Rezervasyon" };

export default async function StaffReservation({ params }: PageProps<"/panel/rezervasyonlar/[id]">) {
  const { id } = await params;
  const client = await api();
  const [r, payments] = await Promise.all([
    load(client.GET("/api/v1/reservations/{id}", { params: { path: { id } } })),
    load(client.GET("/api/v1/reservations/{id}/payments", { params: { path: { id } } })),
  ]);
  const active = r.status === "PENDING" || r.status === "CONFIRMED";
  const movable = r.status === "CONFIRMED" || r.status === "CHECKED_IN" || r.status === "PENDING";
  const rooms = movable
    ? (await load(client.GET("/api/v1/admin/hotels/{id}/rooms", { params: { path: { id: r.hotelId } } }))).filter(
        (room) => room.roomTypeId === r.roomTypeId && room.status === "ACTIVE" && room.id !== r.roomId,
      )
    : [];

  return (
    <div className="space-y-6">
      <p className="text-sm">
        <Link href={`/panel/rezervasyonlar?otel=${r.hotelId}`}>← Otelin rezervasyonları</Link>
      </p>
      <ReservationSummary reservation={r} />
      <Card title="Resepsiyon işlemleri">
        <FrontDeskButtons reservation={r} />
        {r.status === "PENDING" && (
          <div className="mt-4">
            <p className="mb-2 text-sm text-slate-600">Misafirden ödeme al (simülasyon; kart bilgisi istenmez).</p>
            <ActionForm action={pay.bind(null, r.id, randomUUID())} submitLabel="Ödemeyi al" inline testId="payment-form">
              <select name="scenario" className="input" defaultValue="SUCCESS" aria-label="Simülasyon sonucu">
                <option value="SUCCESS">Başarılı ödeme</option>
                <option value="DECLINED">Reddedilen ödeme</option>
              </select>
            </ActionForm>
          </div>
        )}
        {movable && (
          <div className="mt-4">
            <p className="mb-2 text-sm text-slate-600">Aynı tipte başka bir odaya taşı; fiyat değişmez.</p>
            {rooms.length === 0 ? (
              <p className="text-sm text-slate-500">Taşınabilecek başka oda yok.</p>
            ) : (
              <ActionForm action={changeRoom.bind(null, r.id)} submitLabel="Odayı değiştir" variant="secondary" inline>
                <select name="roomId" className="input" aria-label="Yeni oda" defaultValue="">
                  <option value="" disabled>
                    Oda seçin
                  </option>
                  {rooms.map((room) => (
                    <option key={room.id} value={room.id}>
                      {room.roomNumber} (kat {room.floor})
                    </option>
                  ))}
                </select>
              </ActionForm>
            )}
          </div>
        )}
        {active && (
          <div className="mt-4">
            <ActionForm
              action={cancelReservation.bind(null, r.id)}
              submitLabel="İptal et"
              variant="danger"
              confirm="Rezervasyon iptal edilsin mi?"
              inline
            >
              <Field label="İptal nedeni" name="reason" maxLength={500} />
            </ActionForm>
          </div>
        )}
      </Card>
      <div className="grid gap-6 lg:grid-cols-2">
        <ReservationPrice reservation={r} />
        <ReservationHistory reservation={r} payments={payments} />
      </div>
    </div>
  );
}

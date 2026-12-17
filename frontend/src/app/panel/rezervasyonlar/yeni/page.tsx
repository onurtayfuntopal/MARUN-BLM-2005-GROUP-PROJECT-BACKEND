import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { HotelPicker } from "@/components/hotel-picker";
import { PriceBreakdown } from "@/components/price";
import { Card, Empty, Field, Hidden, Notice, PageTitle } from "@/components/ui";
import { createReservation } from "@/lib/actions/reservations";
import { createGuest } from "@/lib/actions/staff";
import { ApiError, api, call, load } from "@/lib/api/client";
import { errorMessage } from "@/lib/errors";
import { addDays, formatMoney, todayInTurkey } from "@/lib/format";
import { panelContext, selectHotel } from "@/lib/panel";
import { schemas } from "@/lib/schemas";

export const metadata = { title: "Yeni rezervasyon" };

const one = (v: string | string[] | undefined) => (typeof v === "string" && v !== "" ? v : undefined);

/** Personelin bir misafir adına rezervasyonu: önce misafir, sonra tarih ve oda tipi. */
export default async function NewStaffReservation({ searchParams }: PageProps<"/panel/rezervasyonlar/yeni">) {
  const params = await searchParams;
  const context = await panelContext();
  const hotel = selectHotel(context, params.otel);
  if (!hotel) return <Empty>Rezervasyon yapabileceğiniz bir otel yok.</Empty>;
  const client = await api();
  const email = one(params.eposta);
  const guestId = one(params.misafir);
  const base = `/panel/rezervasyonlar/yeni?otel=${hotel.id}`;

  const found = email
    ? await load(client.GET("/api/v1/admin/guests", { params: { query: { chainId: hotel.chainId, email } } }))
    : [];
  const today = todayInTurkey();
  const stay = {
    checkIn: one(params.giris) ?? today,
    checkOut: one(params.cikis) ?? addDays(one(params.giris) ?? today, 1),
    guests: one(params.kisi) ?? "1",
  };
  const parsed = guestId ? schemas.change.safeParse(stay) : null;
  let offers: Awaited<ReturnType<typeof availability>> = [];
  let problem: string | null = null;
  if (parsed?.success) {
    try {
      offers = await availability(hotel.id, parsed.data);
    } catch (error) {
      if (!(error instanceof ApiError)) throw error;
      problem = errorMessage(error.code, error.detail);
    }
  }

  async function availability(hotelId: string, s: { checkIn: string; checkOut: string; guests: number }) {
    return call(client.GET("/api/v1/availability", { params: { query: { hotelId, ...s } } }));
  }

  return (
    <div className="space-y-6">
      <PageTitle title={`Yeni rezervasyon · ${hotel.name}`}>
        <HotelPicker hotels={context.hotels} selected={hotel.id} action="/panel/rezervasyonlar/yeni" />
      </PageTitle>

      <Card title="1. Misafir">
        {guestId ? (
          <p className="text-sm">
            Misafir seçildi. <Link href={base}>Başka misafir seç</Link>
          </p>
        ) : (
          <div className="grid gap-6 md:grid-cols-2">
            <div>
              <form action="/panel/rezervasyonlar/yeni" method="get" className="flex items-end gap-2">
                <input type="hidden" name="otel" value={hotel.id} />
                <Field label="Misafirin e-postası" name="eposta" type="email" defaultValue={email} required />
                <button type="submit" className="btn btn-secondary">
                  Ara
                </button>
              </form>
              {email && (
                <ul className="mt-3 space-y-2 text-sm" data-testid="guest-results">
                  {found.length === 0 && <li className="text-slate-500">Bu zincirde kayıtlı misafir yok.</li>}
                  {found.map((g) => (
                    <li key={g.id} className="flex items-center justify-between rounded border border-slate-200 p-2">
                      <span>
                        {g.fullName} · {g.phone}
                      </span>
                      <Link href={`${base}&misafir=${g.id}`} className="btn btn-secondary btn-sm">
                        Seç
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <div>
              <p className="mb-2 text-sm font-medium">Yeni misafir kaydı</p>
              <ActionForm action={createGuest.bind(null, hotel.chainId, base)} schema="guest" submitLabel="Kaydet ve seç">
                <Field label="Ad soyad" name="fullName" required />
                <Field label="E-posta" name="email" type="email" defaultValue={email} required />
                <Field label="Telefon" name="phone" type="tel" required />
              </ActionForm>
            </div>
          </div>
        )}
      </Card>

      {guestId && (
        <Card title="2. Tarihler ve oda">
          <form action="/panel/rezervasyonlar/yeni" method="get" className="mb-4 flex flex-wrap items-end gap-2">
            <input type="hidden" name="otel" value={hotel.id} />
            <input type="hidden" name="misafir" value={guestId} />
            <Field label="Giriş" name="giris" type="date" defaultValue={stay.checkIn} min={today} required />
            <Field label="Çıkış" name="cikis" type="date" defaultValue={stay.checkOut} required />
            <Field label="Kişi" name="kisi" type="number" min={1} max={20} defaultValue={stay.guests} required />
            <button type="submit" className="btn btn-secondary">
              Müsaitliği göster
            </button>
          </form>
          {parsed && !parsed.success && <Notice kind="error">{parsed.error.issues.map((i) => i.message).join(" ")}</Notice>}
          {problem && <Notice kind="error">{problem}</Notice>}
          {parsed?.success && !problem && offers.length === 0 && <Empty>Bu tarihlerde müsait oda yok.</Empty>}
          <div className="space-y-4">
            {offers.map((o) => (
              <div key={o.roomType.id} className="grid gap-4 rounded border border-slate-200 p-4 lg:grid-cols-[1fr_240px]">
                <div>
                  <p className="font-medium">
                    {o.roomType.name} · {o.freeRooms} boş oda
                  </p>
                  <PriceBreakdown nights={o.quote.nights} subtotal={o.quote.subtotal} adjustments={o.quote.adjustments} total={o.quote.total} />
                </div>
                <ActionForm action={createReservation} schema="reserve" submitLabel={`${formatMoney(o.quote.total)} · Rezervasyon yap`}>
                  <Hidden name="roomTypeId" value={o.roomType.id} />
                  <Hidden name="checkIn" value={parsed!.data!.checkIn} />
                  <Hidden name="checkOut" value={parsed!.data!.checkOut} />
                  <Hidden name="guests" value={parsed!.data!.guests} />
                  <Hidden name="guestId" value={guestId} />
                  <Hidden name="expectedTotal" value={o.quote.total} />
                  <Hidden name="after" value="panel" />
                </ActionForm>
              </div>
            ))}
          </div>
        </Card>
      )}
    </div>
  );
}

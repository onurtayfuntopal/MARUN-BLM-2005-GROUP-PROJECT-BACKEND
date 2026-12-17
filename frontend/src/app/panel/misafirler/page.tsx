import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { HotelPicker } from "@/components/hotel-picker";
import { Card, Empty, Field, PageTitle } from "@/components/ui";
import { createGuest, linkGuestAccount, updateGuest } from "@/lib/actions/staff";
import { api, load } from "@/lib/api/client";
import { panelContext, selectHotel } from "@/lib/panel";

export const metadata = { title: "Misafirler" };

export default async function GuestsPage({ searchParams }: PageProps<"/panel/misafirler">) {
  const params = await searchParams;
  const context = await panelContext();
  const hotel = selectHotel(context, params.otel);
  if (!hotel) return <Empty>Misafir kaydı görebileceğiniz bir otel yok.</Empty>;
  const email = typeof params.eposta === "string" ? params.eposta.trim() : "";
  const guests = email
    ? await load((await api()).GET("/api/v1/admin/guests", { params: { query: { chainId: hotel.chainId, email } } }))
    : [];

  return (
    <div className="space-y-6">
      <PageTitle title={`Misafirler · ${hotel.chainName}`}>
        <HotelPicker hotels={context.hotels} selected={hotel.id} action="/panel/misafirler" />
      </PageTitle>
      <p className="text-sm text-slate-600">Misafir kayıtları zincire aittir; aynı zincirin bütün otelleri görür.</p>
      <div className="grid gap-6 md:grid-cols-2">
        <Card title="E-postayla ara">
          <form action="/panel/misafirler" method="get" className="flex items-end gap-2">
            <input type="hidden" name="otel" value={hotel.id} />
            <Field label="E-posta" name="eposta" type="email" defaultValue={email} required />
            <button type="submit" className="btn btn-secondary">
              Ara
            </button>
          </form>
        </Card>
        <Card title="Yeni misafir">
          <ActionForm action={createGuest.bind(null, hotel.chainId, null)} schema="guest" submitLabel="Kaydet">
            <Field label="Ad soyad" name="fullName" required />
            <Field label="E-posta" name="email" type="email" required />
            <Field label="Telefon" name="phone" type="tel" required />
          </ActionForm>
        </Card>
      </div>
      {email && guests.length === 0 && <Empty>Bu e-postayla kayıtlı misafir yok.</Empty>}
      {guests.map((g) => (
        <Card key={g.id} title={g.fullName}>
          <p className="mb-3 text-sm text-slate-600">
            {g.email} · {g.phone} · {g.userId ? "Müşteri hesabına bağlı" : "Hesaba bağlı değil"}
          </p>
          <div className="mb-4 flex flex-wrap gap-3 text-sm">
            <Link href={`/panel/misafirler/${g.id}`}>Rezervasyon geçmişi</Link>
            <Link href={`/panel/rezervasyonlar/yeni?otel=${hotel.id}&misafir=${g.id}`}>Rezervasyon yap</Link>
          </div>
          <div className="grid gap-6 md:grid-cols-2">
            <ActionForm action={updateGuest.bind(null, g.id)} schema="guest" submitLabel="Bilgileri kaydet" variant="secondary">
              <Field label="Ad soyad" name="fullName" defaultValue={g.fullName} required />
              <Field label="E-posta" name="email" type="email" defaultValue={g.email} required />
              <Field label="Telefon" name="phone" type="tel" defaultValue={g.phone} required />
            </ActionForm>
            {!g.userId && (
              <ActionForm action={linkGuestAccount.bind(null, g.id)} schema="linkAccount" submitLabel="Hesaba bağla" variant="secondary">
                <p className="text-sm text-slate-600">Kimliği kontrol ettikten sonra misafiri müşteri hesabına bağlayın.</p>
                <Field label="Müşteri hesabının e-postası" name="email" type="email" required />
              </ActionForm>
            )}
          </div>
        </Card>
      ))}
    </div>
  );
}

import { ActionForm } from "@/components/action-form";
import { HotelHeader } from "@/components/admin/hotel-header";
import { Card, Field } from "@/components/ui";
import { setHotelActive, updateHotel } from "@/lib/actions/admin";
import { hasRole } from "@/lib/auth/session";
import { panelContext } from "@/lib/panel";

export const metadata = { title: "Otel yönetimi" };

export default async function HotelAdmin({ params }: PageProps<"/panel/oteller/[id]">) {
  const { id } = await params;
  const [{ hotel, header }, context] = await Promise.all([HotelHeader({ hotelId: id, active: "genel" }), panelContext()]);
  const chainLevel = hasRole(context.user, "SUPER_ADMIN") || context.user.roles.some((g) => g.role === "CHAIN_ADMIN" && g.chainId === hotel.chainId);
  return (
    <div>
      {header}
      <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
        <Card title="Otel bilgileri">
          <ActionForm action={updateHotel.bind(null, hotel.id)} schema="hotel" submitLabel="Kaydet">
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Otel adı" name="name" defaultValue={hotel.name} required />
              <Field label="Şehir" name="city" defaultValue={hotel.city} required />
              <Field label="Adres" name="address" defaultValue={hotel.address} required className="sm:col-span-2" />
              <Field label="Telefon" name="phone" type="tel" defaultValue={hotel.phone} />
              <Field label="E-posta" name="email" type="email" defaultValue={hotel.email} />
              <Field label="Yıldız" name="starRating" type="number" min={1} max={5} defaultValue={hotel.starRating} required />
              <div className="grid grid-cols-2 gap-2">
                <Field label="Giriş saati" name="checkInTime" type="time" defaultValue={hotel.checkInTime?.slice(0, 5)} />
                <Field label="Çıkış saati" name="checkOutTime" type="time" defaultValue={hotel.checkOutTime?.slice(0, 5)} />
              </div>
            </div>
          </ActionForm>
        </Card>
        {chainLevel && (
          <Card title="Satış durumu">
            <p className="mb-3 text-sm text-slate-600">
              {hotel.active
                ? "Otel aramalarda görünüyor. Pasifleştirilirse yeni rezervasyon alınmaz; mevcut rezervasyonlar sürer."
                : "Otel pasif; aramalarda görünmüyor."}
            </p>
            <ActionForm
              action={setHotelActive.bind(null, hotel.id, !hotel.active)}
              submitLabel={hotel.active ? "Pasifleştir" : "Satışa aç"}
              variant={hotel.active ? "danger" : "primary"}
              confirm={hotel.active ? "Otel pasifleştirilsin mi?" : undefined}
            />
          </Card>
        )}
      </div>
    </div>
  );
}

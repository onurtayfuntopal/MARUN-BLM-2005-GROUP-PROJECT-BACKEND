import { Badge, Tabs } from "@/components/ui";
import { api, load } from "@/lib/api/client";

export const HOTEL_TABS = [
  ["genel", "", "Genel"],
  ["oda-tipleri", "/oda-tipleri", "Oda tipleri"],
  ["odalar", "/odalar", "Odalar"],
  ["gorseller", "/gorseller", "Görseller"],
  ["personel", "/personel", "Personel"],
  ["fiyat-kurallari", "/fiyat-kurallari", "Fiyat kuralları"],
  ["raporlar", "/raporlar", "Raporlar"],
] as const;

/** Otel yönetim sayfalarının başlığı ve sekmeleri; oteli Java'dan (kapsam kontrolüyle) okur. */
export async function HotelHeader({ hotelId, active }: { hotelId: string; active: (typeof HOTEL_TABS)[number][0] }) {
  const hotel = await load((await api()).GET("/api/v1/admin/hotels/{id}", { params: { path: { id: hotelId } } }));
  return {
    hotel,
    header: (
      <>
        <div className="mb-4">
          <p className="text-sm text-slate-500">{hotel.chainName}</p>
          <h1 className="flex flex-wrap items-center gap-3 text-2xl font-semibold">
            {hotel.name}
            {!hotel.active && <Badge tone="error">Pasif</Badge>}
          </h1>
        </div>
        <Tabs
          active={active}
          items={HOTEL_TABS.map(([key, suffix, label]) => ({ key, label, href: `/panel/oteller/${hotelId}${suffix}` }))}
        />
      </>
    ),
  };
}

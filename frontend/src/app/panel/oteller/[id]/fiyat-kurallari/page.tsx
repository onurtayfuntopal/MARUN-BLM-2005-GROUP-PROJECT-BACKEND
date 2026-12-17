import { HotelHeader } from "@/components/admin/hotel-header";
import { PricingSection } from "@/components/admin/pricing-section";
import { ApiError, api, call, load } from "@/lib/api/client";

export const metadata = { title: "Fiyat kuralları" };

export default async function HotelPricing({ params }: PageProps<"/panel/oteller/[id]/fiyat-kurallari">) {
  const { id } = await params;
  const client = await api();
  const [{ hotel, header }, rules] = await Promise.all([
    HotelHeader({ hotelId: id, active: "fiyat-kurallari" }),
    load(client.GET("/api/v1/admin/pricing-rules", { params: { query: { hotelId: id } } })),
  ]);
  // Zincir kuralları yalnızca zincir yöneticisine açık; otel müdürü göremezse bölüm gösterilmez.
  let inherited;
  try {
    inherited = await call(client.GET("/api/v1/admin/pricing-rules", { params: { query: { chainId: hotel.chainId } } }));
  } catch (error) {
    if (!(error instanceof ApiError) || (error.status !== 403 && error.status !== 404)) throw error;
  }
  return (
    <div>
      {header}
      <PricingSection rules={rules} chainId={hotel.chainId} hotelId={id} inherited={inherited} />
    </div>
  );
}

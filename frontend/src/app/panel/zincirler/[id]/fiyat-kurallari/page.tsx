import { ChainHeader } from "@/components/admin/chain-header";
import { PricingSection } from "@/components/admin/pricing-section";
import { api, load } from "@/lib/api/client";

export const metadata = { title: "Zincir fiyat kuralları" };

export default async function ChainPricing({ params }: PageProps<"/panel/zincirler/[id]/fiyat-kurallari">) {
  const { id } = await params;
  const [{ header }, rules] = await Promise.all([
    ChainHeader({ chainId: id, active: "fiyat-kurallari" }),
    (async () => load((await api()).GET("/api/v1/admin/pricing-rules", { params: { query: { chainId: id } } })))(),
  ]);
  return (
    <div>
      {header}
      <PricingSection rules={rules} chainId={id} hotelId={null} />
    </div>
  );
}

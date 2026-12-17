import { HotelHeader } from "@/components/admin/hotel-header";
import { ReportsSection } from "@/components/admin/reports-section";

export const metadata = { title: "Otel raporları" };

export default async function HotelReports({ params, searchParams }: PageProps<"/panel/oteller/[id]/raporlar">) {
  const { id } = await params;
  const { header } = await HotelHeader({ hotelId: id, active: "raporlar" });
  return (
    <div>
      {header}
      <ReportsSection scope={{ hotelId: id }} params={await searchParams} path={`/panel/oteller/${id}/raporlar`} />
    </div>
  );
}

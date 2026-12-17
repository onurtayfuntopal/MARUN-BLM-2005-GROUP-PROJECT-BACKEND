import { ChainHeader } from "@/components/admin/chain-header";
import { ReportsSection } from "@/components/admin/reports-section";

export const metadata = { title: "Zincir raporları" };

export default async function ChainReports({ params, searchParams }: PageProps<"/panel/zincirler/[id]/raporlar">) {
  const { id } = await params;
  const { header } = await ChainHeader({ chainId: id, active: "raporlar" });
  return (
    <div>
      {header}
      <ReportsSection scope={{ chainId: id }} params={await searchParams} path={`/panel/zincirler/${id}/raporlar`} />
    </div>
  );
}

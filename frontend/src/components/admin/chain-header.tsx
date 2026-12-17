import { notFound } from "next/navigation";
import { Badge, Tabs } from "@/components/ui";
import { panelContext } from "@/lib/panel";

const TABS = [
  ["genel", "", "Oteller"],
  ["personel", "/personel", "Personel"],
  ["fiyat-kurallari", "/fiyat-kurallari", "Fiyat kuralları"],
  ["raporlar", "/raporlar", "Raporlar"],
] as const;

/** Zincir yönetim sayfalarının başlığı; zincir, kullanıcının yönettiği zincirler arasından bulunur. */
export async function ChainHeader({ chainId, active }: { chainId: string; active: (typeof TABS)[number][0] }) {
  const context = await panelContext();
  const chain = context.chains.find((c) => c.id === chainId);
  if (!chain) notFound();
  return {
    chain,
    context,
    header: (
      <>
        <h1 className="mb-4 flex flex-wrap items-center gap-3 text-2xl font-semibold">
          {chain.name}
          {!chain.active && <Badge tone="error">Pasif</Badge>}
        </h1>
        <Tabs active={active} items={TABS.map(([key, suffix, label]) => ({ key, label, href: `/panel/zincirler/${chainId}${suffix}` }))} />
      </>
    ),
  };
}

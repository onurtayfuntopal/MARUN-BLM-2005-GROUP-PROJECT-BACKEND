import { ChainHeader } from "@/components/admin/chain-header";
import { StaffSection } from "@/components/admin/staff-section";
import { api, load } from "@/lib/api/client";

export const metadata = { title: "Zincir personeli" };

export default async function ChainStaff({ params }: PageProps<"/panel/zincirler/[id]/personel">) {
  const { id } = await params;
  const [{ context, header }, users] = await Promise.all([
    ChainHeader({ chainId: id, active: "personel" }),
    (async () => load((await api()).GET("/api/v1/admin/users")))(),
  ]);
  const hotels = context.hotels.filter((h) => h.chainId === id).map((h) => [h.id, h.name] as const);
  return (
    <div>
      {header}
      <p className="mb-4 text-sm text-slate-600">
        Otel müdürü ve resepsiyon hesapları bir otele bağlıdır; kapsam olarak oteli seçin.
        {context.superAdmin && " Zincir adminleri Yönetim sayfasından açılır."}
      </p>
      <StaffSection
        users={users}
        belongs={(g) => g.chainId === id}
        roles={["HOTEL_MANAGER", "RECEPTIONIST"]}
        scopeId={null}
        scopeOptions={hotels}
        canDisable={context.superAdmin}
        currentUserId={context.user.id}
      />
    </div>
  );
}

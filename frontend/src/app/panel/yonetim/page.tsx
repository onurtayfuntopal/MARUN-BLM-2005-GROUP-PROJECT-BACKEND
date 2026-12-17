import Link from "next/link";
import { redirect } from "next/navigation";
import { ActionForm } from "@/components/action-form";
import { StaffSection } from "@/components/admin/staff-section";
import { Badge, Card, Field, PageTitle } from "@/components/ui";
import { createChain, setChainActive } from "@/lib/actions/admin";
import { api, load } from "@/lib/api/client";
import { panelContext } from "@/lib/panel";

export const metadata = { title: "Sistem yönetimi" };

export default async function SystemAdmin() {
  const context = await panelContext();
  if (!context.superAdmin) redirect("/yetkisiz?kod=FORBIDDEN");
  const users = await load((await api()).GET("/api/v1/admin/users"));
  return (
    <div className="space-y-6">
      <PageTitle title="Sistem yönetimi" />
      <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
        <Card title="Zincirler">
          <ul className="divide-y divide-slate-100" data-testid="chains">
            {context.chains.map((c) => (
              <li key={c.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                <span className="flex items-center gap-2">
                  <Link href={`/panel/zincirler/${c.id}`}>{c.name}</Link>
                  {!c.active && <Badge tone="error">Pasif</Badge>}
                </span>
                <ActionForm
                  action={setChainActive.bind(null, c.id, !c.active)}
                  submitLabel={c.active ? "Pasifleştir" : "Etkinleştir"}
                  variant="secondary"
                  confirm={c.active ? `${c.name} pasifleştirilsin mi? Otelleri aramalarda görünmez.` : undefined}
                />
              </li>
            ))}
          </ul>
        </Card>
        <Card title="Yeni zincir">
          <ActionForm action={createChain} schema="chain" submitLabel="Zincir oluştur" resetOnSuccess>
            <Field label="Zincir adı" name="name" required />
          </ActionForm>
        </Card>
      </div>
      <h2 className="text-xl font-semibold">Süper adminler ve zincir adminleri</h2>
      <StaffSection
        users={users}
        belongs={(g) => g.role === "SUPER_ADMIN" || g.role === "CHAIN_ADMIN"}
        roles={["CHAIN_ADMIN", "SUPER_ADMIN"]}
        scopeId={null}
        scopeOptions={context.chains.map((c) => [c.id, c.name] as const)}
        canDisable
        currentUserId={context.user.id}
      />
    </div>
  );
}

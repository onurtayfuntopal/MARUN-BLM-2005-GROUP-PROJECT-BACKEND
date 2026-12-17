import Link from "next/link";
import { Card, PageTitle } from "@/components/ui";
import { ROLE_LABELS } from "@/lib/format";
import { panelContext } from "@/lib/panel";

export const metadata = { title: "Panel" };

export default async function PanelHome() {
  const context = await panelContext();
  return (
    <div className="space-y-6">
      <PageTitle title={`Hoş geldiniz, ${context.user.fullName}`} />
      <Card title="Rolleriniz">
        <ul className="space-y-1 text-sm">
          {context.user.roles.map((g) => (
            <li key={g.id}>
              <strong>{ROLE_LABELS[g.role]}</strong>
              {g.hotelName ? ` · ${g.hotelName}` : g.chainName ? ` · ${g.chainName}` : ""}
            </li>
          ))}
        </ul>
      </Card>
      {context.hotels.length > 0 && (
        <Card title="Oteller">
          <ul className="grid gap-2 sm:grid-cols-2">
            {context.hotels.map((h) => (
              <li key={h.id} className="rounded border border-slate-200 p-3">
                <p className="font-medium">{h.name}</p>
                <p className="text-xs text-slate-500">{h.chainName}</p>
                <div className="mt-2 flex flex-wrap gap-3 text-sm">
                  <Link href={`/panel/bugun?otel=${h.id}`}>Bugün</Link>
                  <Link href={`/panel/rezervasyonlar?otel=${h.id}`}>Rezervasyonlar</Link>
                  {context.managedHotelIds.has(h.id) && <Link href={`/panel/oteller/${h.id}`}>Yönet</Link>}
                </div>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
}

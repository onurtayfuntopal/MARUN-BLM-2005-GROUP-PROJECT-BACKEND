import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { ChainHeader } from "@/components/admin/chain-header";
import { Badge, Card, Empty, Field } from "@/components/ui";
import { createHotel, renameChain } from "@/lib/actions/admin";

export const metadata = { title: "Zincir yönetimi" };

export default async function ChainAdmin({ params }: PageProps<"/panel/zincirler/[id]">) {
  const { id } = await params;
  const { chain, context, header } = await ChainHeader({ chainId: id, active: "genel" });
  const hotels = context.hotels.filter((h) => h.chainId === id && context.managedHotelIds.has(h.id));
  return (
    <div className="space-y-6">
      {header}
      <Card title={`Oteller (${hotels.length})`}>
        {hotels.length === 0 ? (
          <Empty>Henüz otel yok.</Empty>
        ) : (
          <ul className="divide-y divide-slate-100" data-testid="chain-hotels">
            {hotels.map((h) => (
              <li key={h.id} className="flex items-center justify-between py-2">
                <Link href={`/panel/oteller/${h.id}`}>{h.name}</Link>
                {h.active ? <Badge tone="success">Satışta</Badge> : <Badge tone="error">Pasif</Badge>}
              </li>
            ))}
          </ul>
        )}
      </Card>
      <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
        <Card title="Yeni otel">
          <ActionForm action={createHotel.bind(null, id)} schema="hotel" submitLabel="Otel oluştur">
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Otel adı" name="name" required />
              <Field label="Şehir" name="city" required />
              <Field label="Adres" name="address" required className="sm:col-span-2" />
              <Field label="Telefon" name="phone" type="tel" />
              <Field label="E-posta" name="email" type="email" />
              <Field label="Yıldız" name="starRating" type="number" min={1} max={5} defaultValue={4} required />
              <div className="grid grid-cols-2 gap-2">
                <Field label="Giriş saati" name="checkInTime" type="time" defaultValue="14:00" />
                <Field label="Çıkış saati" name="checkOutTime" type="time" defaultValue="12:00" />
              </div>
            </div>
          </ActionForm>
        </Card>
        <Card title="Zincir adı">
          <ActionForm action={renameChain.bind(null, id)} schema="chain" submitLabel="Kaydet" variant="secondary">
            <Field label="Ad" name="name" defaultValue={chain.name} required />
          </ActionForm>
        </Card>
      </div>
    </div>
  );
}

import Link from "next/link";
import { panelContext } from "@/lib/panel";

export default async function PanelLayout({ children }: LayoutProps<"/panel">) {
  const context = await panelContext();
  const managed = context.hotels.filter((h) => context.managedHotelIds.has(h.id));
  return (
    <div className="grid gap-8 md:grid-cols-[220px_1fr]">
      <aside className="text-sm">
        <nav aria-label="Panel menüsü" className="space-y-6">
          {context.hotels.length > 0 && (
            <Section title="Resepsiyon">
              <NavLink href="/panel/bugun">Bugün</NavLink>
              <NavLink href="/panel/rezervasyonlar">Rezervasyonlar</NavLink>
              <NavLink href="/panel/rezervasyonlar/yeni">Yeni rezervasyon</NavLink>
              <NavLink href="/panel/misafirler">Misafirler</NavLink>
            </Section>
          )}
          {managed.length > 0 && (
            <Section title="Oteller">
              {managed.map((h) => (
                <NavLink key={h.id} href={`/panel/oteller/${h.id}`}>
                  {h.name}
                </NavLink>
              ))}
            </Section>
          )}
          {context.chains.length > 0 && (
            <Section title="Zincirler">
              {context.chains.map((c) => (
                <NavLink key={c.id} href={`/panel/zincirler/${c.id}`}>
                  {c.name}
                </NavLink>
              ))}
            </Section>
          )}
          {context.superAdmin && (
            <Section title="Sistem">
              <NavLink href="/panel/yonetim">Yönetim</NavLink>
            </Section>
          )}
        </nav>
      </aside>
      <div className="min-w-0">{children}</div>
    </div>
  );
}

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div>
      <p className="mb-2 text-xs font-semibold tracking-wide text-slate-500 uppercase">{title}</p>
      <ul className="space-y-1">{children}</ul>
    </div>
  );
}

function NavLink({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <li>
      <Link href={href} className="block rounded px-2 py-1 text-slate-700 hover:bg-slate-100 hover:no-underline">
        {children}
      </Link>
    </li>
  );
}

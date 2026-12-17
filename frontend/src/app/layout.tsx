import type { Metadata } from "next";
import Link from "next/link";
import { logout } from "@/lib/actions/auth";
import { currentUser, hasRole, isStaff } from "@/lib/auth/session";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "MARUN Otel", template: "%s · MARUN Otel" },
  description: "Otel zinciri rezervasyon sistemi",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="tr">
      <body className="flex min-h-screen flex-col">
        <Header />
        <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8">{children}</main>
        <footer className="border-t border-slate-200 py-4 text-center text-xs text-slate-500">
          MARUN Otel Zinciri · BLM 2005 grup projesi · Ödemeler simülasyondur
        </footer>
      </body>
    </html>
  );
}

async function Header() {
  const user = await currentUser();
  return (
    <header className="border-b border-slate-200 bg-white">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-3 px-4 py-3">
        <Link href="/" className="text-lg font-semibold text-teal-800 no-underline hover:no-underline">
          MARUN Otel
        </Link>
        <nav aria-label="Ana menü" className="flex flex-wrap items-center gap-4 text-sm">
          <Link href="/">Otel ara</Link>
          {user ? (
            <>
              {hasRole(user, "CUSTOMER") && <Link href="/hesabim/rezervasyonlar">Rezervasyonlarım</Link>}
              {isStaff(user) && <Link href="/panel">Panel</Link>}
              <Link href="/hesabim" title={user.email}>
                {user.fullName}
              </Link>
              <form action={logout}>
                <button type="submit" className="btn btn-secondary btn-sm">
                  Çıkış
                </button>
              </form>
            </>
          ) : (
            <>
              <Link href="/giris">Giriş</Link>
              <Link href="/kayit" className="btn btn-primary btn-sm">
                Kayıt ol
              </Link>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}

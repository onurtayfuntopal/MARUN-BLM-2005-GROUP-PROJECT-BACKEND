import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { Field, Hidden, Notice } from "@/components/ui";
import { login } from "@/lib/actions/auth";

export const metadata = { title: "Giriş" };

export default async function LoginPage({ searchParams }: PageProps<"/giris">) {
  const { next, sifre } = await searchParams;
  const target = typeof next === "string" ? next : "";
  return (
    <div className="mx-auto max-w-sm">
      <h1 className="mb-6 text-2xl font-semibold">Giriş yap</h1>
      {sifre === "degisti" && (
        <div className="mb-4">
          <Notice kind="success">Şifreniz değişti. Yeni şifrenizle giriş yapın.</Notice>
        </div>
      )}
      <div className="card">
        <ActionForm action={login} schema="login" submitLabel="Giriş yap" testId="login-form">
          <Hidden name="next" value={target} />
          <Field label="E-posta" name="email" type="email" autoComplete="username" required />
          <Field label="Şifre" name="password" type="password" autoComplete="current-password" required />
        </ActionForm>
      </div>
      <p className="mt-4 text-center text-sm text-slate-600">
        Hesabınız yok mu? <Link href={target ? `/kayit?next=${encodeURIComponent(target)}` : "/kayit"}>Kayıt olun</Link>
      </p>
    </div>
  );
}

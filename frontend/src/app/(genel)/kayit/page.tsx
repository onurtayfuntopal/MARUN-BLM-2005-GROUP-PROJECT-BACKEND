import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { Field, Hidden } from "@/components/ui";
import { register } from "@/lib/actions/auth";

export const metadata = { title: "Kayıt ol" };

export default async function RegisterPage({ searchParams }: PageProps<"/kayit">) {
  const { next } = await searchParams;
  return (
    <div className="mx-auto max-w-sm">
      <h1 className="mb-6 text-2xl font-semibold">Kayıt ol</h1>
      <div className="card">
        <ActionForm action={register} schema="register" submitLabel="Hesap oluştur" testId="register-form">
          <Hidden name="next" value={typeof next === "string" ? next : ""} />
          <Field label="Ad soyad" name="fullName" autoComplete="name" required />
          <Field label="E-posta" name="email" type="email" autoComplete="email" required />
          <Field label="Telefon" name="phone" type="tel" autoComplete="tel" hint="İlk rezervasyonda gerekir." />
          <Field label="Şifre" name="password" type="password" autoComplete="new-password" required hint="En az 8 karakter." />
          <Field label="Şifre (tekrar)" name="passwordRepeat" type="password" autoComplete="new-password" required />
        </ActionForm>
      </div>
      <p className="mt-4 text-center text-sm text-slate-600">
        Zaten hesabınız var mı? <Link href="/giris">Giriş yapın</Link>
      </p>
    </div>
  );
}

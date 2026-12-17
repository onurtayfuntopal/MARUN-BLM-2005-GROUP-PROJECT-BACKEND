import { ActionForm } from "@/components/action-form";
import { Badge, Card, Field, Notice, PageTitle } from "@/components/ui";
import { changePassword, updateProfile } from "@/lib/actions/account";
import { requireUser } from "@/lib/auth/session";
import { ROLE_LABELS } from "@/lib/format";

export const metadata = { title: "Hesabım" };

export default async function AccountPage({ searchParams }: PageProps<"/hesabim">) {
  const { sifre } = await searchParams;
  const user = await requireUser();
  return (
    <div className="space-y-6">
      <PageTitle title="Hesabım" />
      {(user.mustChangePassword || sifre === "gerekli") && (
        <Notice kind="warning">
          Hesabınız geçici bir şifreyle açıldı. Devam etmeden önce aşağıdan yeni bir şifre belirleyin.
        </Notice>
      )}
      <div className="grid gap-6 md:grid-cols-2">
        <Card title="Profil">
          <p className="mb-3 text-sm text-slate-600">{user.email}</p>
          <div className="mb-4 flex flex-wrap gap-2">
            {user.roles.map((g) => (
              <Badge key={g.id} tone="info">
                {ROLE_LABELS[g.role]}
                {g.hotelName ? ` · ${g.hotelName}` : g.chainName ? ` · ${g.chainName}` : ""}
              </Badge>
            ))}
          </div>
          {!user.mustChangePassword && (
            <ActionForm action={updateProfile} schema="profile" submitLabel="Kaydet">
              <Field label="Ad soyad" name="fullName" defaultValue={user.fullName} required />
              <Field label="Telefon" name="phone" type="tel" defaultValue={user.phone} />
            </ActionForm>
          )}
        </Card>
        <Card title="Şifre değiştir">
          <p className="mb-3 text-sm text-slate-600">Şifre değişince açık oturumlarınız kapanır; yeniden giriş yaparsınız.</p>
          <ActionForm action={changePassword} schema="password" submitLabel="Şifreyi değiştir" testId="password-form">
            <Field label="Mevcut şifre" name="currentPassword" type="password" autoComplete="current-password" required />
            <Field label="Yeni şifre" name="newPassword" type="password" autoComplete="new-password" required hint="En az 8 karakter." />
            <Field label="Yeni şifre (tekrar)" name="newPasswordRepeat" type="password" autoComplete="new-password" required />
          </ActionForm>
        </Card>
      </div>
    </div>
  );
}

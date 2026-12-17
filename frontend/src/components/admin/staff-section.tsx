import { ActionForm } from "@/components/action-form";
import { Badge, Card, Empty, Field, Select } from "@/components/ui";
import { createStaff, revokeRole, setUserActive } from "@/lib/actions/admin";
import type { Schemas } from "@/lib/api/client";
import { ROLE_LABELS } from "@/lib/format";

type Profile = Schemas["AccountProfile"];
type Grant = Schemas["RoleGrantView"];
type StaffRole = "SUPER_ADMIN" | "CHAIN_ADMIN" | "HOTEL_MANAGER" | "RECEPTIONIST";

/**
 * Bir kapsamdaki personel ve yeni hesap formu. Listede yalnızca bu kapsama ait roller gösterilir; hangi rolü
 * kimin verebileceğine Java karar verir.
 */
export function StaffSection({
  users,
  belongs,
  roles,
  scopeId,
  scopeOptions,
  canDisable,
  currentUserId,
}: {
  users: Profile[];
  /** Rol bu sayfanın kapsamına mı ait. */
  belongs: (grant: Grant) => boolean;
  /** Yeni hesapta seçilebilecek roller. */
  roles: StaffRole[];
  /** Kapsam sabitse (otel/zincir sayfası) kimliği. */
  scopeId: string | null;
  /** Kapsam seçilecekse seçenekler (ör. zincirler). */
  scopeOptions?: ReadonlyArray<readonly [string, string]>;
  canDisable: boolean;
  currentUserId: string;
}) {
  const rows = users
    .map((u) => ({ user: u, grants: u.roles.filter(belongs) }))
    .filter((r) => r.grants.length > 0);

  return (
    <div className="space-y-6">
      <Card title="Personel">
        {rows.length === 0 ? (
          <Empty>Bu kapsamda personel yok.</Empty>
        ) : (
          <table className="table" data-testid="staff-list">
            <thead>
              <tr>
                <th>Ad</th>
                <th>Roller</th>
                <th>Durum</th>
                {canDisable && <th>Hesap</th>}
              </tr>
            </thead>
            <tbody>
              {rows.map(({ user, grants }) => (
                <tr key={user.id}>
                  <td>
                    {user.fullName}
                    <div className="text-xs text-slate-500">{user.email}</div>
                  </td>
                  <td>
                    <ul className="space-y-1">
                      {grants.map((g) => (
                        <li key={g.id} className="flex flex-wrap items-center gap-2">
                          <span>
                            {ROLE_LABELS[g.role]}
                            {g.hotelName ? ` · ${g.hotelName}` : g.chainName ? ` · ${g.chainName}` : ""}
                          </span>
                          {user.id !== currentUserId && (
                            <ActionForm
                              action={revokeRole.bind(null, user.id, g.id)}
                              submitLabel="Geri al"
                              variant="secondary"
                              confirm={`${user.fullName} kullanıcısının ${ROLE_LABELS[g.role]} rolü geri alınsın mı?`}
                            />
                          )}
                        </li>
                      ))}
                    </ul>
                  </td>
                  <td>
                    {user.active ? <Badge tone="success">Aktif</Badge> : <Badge tone="error">Devre dışı</Badge>}
                    {user.mustChangePassword && (
                      <div className="mt-1">
                        <Badge tone="warning">Geçici şifre</Badge>
                      </div>
                    )}
                  </td>
                  {canDisable && (
                    <td>
                      {user.id !== currentUserId && (
                        <ActionForm
                          action={setUserActive.bind(null, user.id, !user.active)}
                          submitLabel={user.active ? "Devre dışı bırak" : "Etkinleştir"}
                          variant={user.active ? "danger" : "secondary"}
                          confirm={user.active ? "Hesap devre dışı bırakılsın mı? Açık oturumları hemen kapanır." : undefined}
                        />
                      )}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
      {roles.length > 0 && (
        <Card title="Yeni personel hesabı">
          <p className="mb-3 text-sm text-slate-600">
            Hesap geçici bir şifreyle açılır. Şifre yalnızca bir kez gösterilir; kişi ilk girişte kendi şifresini
            belirler.
          </p>
          <ActionForm action={createStaff.bind(null, scopeId)} schema="staff" submitLabel="Hesap aç" resetOnSuccess testId="staff-form">
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Ad soyad" name="fullName" required />
              <Field label="E-posta" name="email" type="email" required />
              <Field label="Telefon" name="phone" type="tel" />
              <Select label="Rol" name="role" required options={roles.map((r) => [r, ROLE_LABELS[r]] as const)} defaultValue={roles[0]} />
              {scopeOptions && <Select label="Kapsam" name="scopeId" options={scopeOptions} />}
            </div>
          </ActionForm>
        </Card>
      )}
    </div>
  );
}

import "server-only";
import { redirect } from "next/navigation";
import { ApiError, toLogin } from "@/lib/api/client";
import { errorMessage, fieldLabel } from "@/lib/errors";
import { formValues, type ActionState } from "@/lib/form";
import { schemas, type SchemaName, type SchemaOutput } from "@/lib/schemas";

export type Parsed<N extends SchemaName> = { ok: true; value: SchemaOutput<N> } | { ok: false; state: ActionState };

/** Formu, tarayıcıdakiyle aynı şemayla doğrular. */
export function parse<N extends SchemaName>(name: N, data: FormData): Parsed<N> {
  const result = schemas[name].safeParse(formValues(data));
  if (result.success) {
    return { ok: true, value: result.data as SchemaOutput<N> };
  }
  return {
    ok: false,
    state: { error: "Girilen bilgileri kontrol edin.", problems: result.error.issues.map((i) => i.message) },
  };
}

/**
 * İşlemi çalıştırır; API hatasını kullanıcıya gösterilecek duruma çevirir. Oturum bittiyse giriş sayfasına
 * yönlendirir (giriş formu hariç: {@code credentials}). Next.js'in yönlendirme gibi kendi hataları olduğu gibi geçer.
 */
export async function run(
  action: () => Promise<ActionState | void>,
  options: { credentials?: boolean } = {},
): Promise<ActionState> {
  try {
    return (await action()) ?? { ok: true };
  } catch (error) {
    if (!(error instanceof ApiError)) throw error;
    // Giriş formunda 401 oturumun bittiği değil, bilgilerin yanlış olduğu anlamına gelir.
    if (error.status === 401 && options.credentials) return { error: "E-posta veya şifre hatalı." };
    if (error.status === 401) await toLogin();
    if (error.code === "PASSWORD_CHANGE_REQUIRED") redirect("/hesabim?sifre=gerekli");
    return {
      error: errorMessage(error.code, error.detail),
      problems: error.fieldErrors.map((p) => `${fieldLabel(p.field)}: geçersiz değer`),
    };
  }
}

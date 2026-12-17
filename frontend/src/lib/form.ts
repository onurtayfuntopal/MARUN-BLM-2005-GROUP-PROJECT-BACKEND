/** Server Action sonucu; istemcideki form bunu gösterir. */
export type ActionState = {
  ok?: boolean;
  /** Başarı mesajı. */
  message?: string;
  /** Hata mesajı (Türkçe). */
  error?: string;
  /** Alan bazında hatalar: "Alan: açıklama". */
  problems?: string[];
  /** İşlemin döndürdüğü ve bir kez gösterilmesi gereken bilgi (ör. geçici şifre). */
  secret?: string;
};

export const initialState: ActionState = {};

/** FormData'yı düz nesneye çevirir; aynı adla birden çok değer dizi olur. */
export function formValues(data: FormData): Record<string, string | string[]> {
  const values: Record<string, string | string[]> = {};
  for (const [key, raw] of data.entries()) {
    if (typeof raw !== "string") continue;
    const existing = values[key];
    if (existing === undefined) values[key] = raw;
    else values[key] = Array.isArray(existing) ? [...existing, raw] : [existing, raw];
  }
  return values;
}

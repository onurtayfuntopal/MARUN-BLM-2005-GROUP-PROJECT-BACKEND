import { ActionForm } from "@/components/action-form";
import { Badge, Card, Empty, Field, Select } from "@/components/ui";
import { createPricingRule, setRuleActive, updateRuleMultiplier } from "@/lib/actions/admin";
import type { Schemas } from "@/lib/api/client";
import { formatMultiplier, MONTH_LABELS, MONTHS, RULE_LABELS, RULE_THRESHOLD } from "@/lib/format";

type Rule = Schemas["PricingRuleView"];

/** Zincirin genel veya otelin kendi fiyat kuralları. */
export function PricingSection({
  rules,
  chainId,
  hotelId,
  inherited,
}: {
  rules: Rule[];
  chainId: string;
  hotelId: string | null;
  /** Otel sayfasında zincirin kuralları (salt okunur). */
  inherited?: Rule[];
}) {
  const ownTypes = new Set(rules.filter((r) => r.active).map((r) => r.type));
  return (
    <div className="space-y-6">
      <Card title={hotelId ? "Otelin kuralları" : "Zincirin genel kuralları"}>
        <p className="mb-3 text-sm text-slate-600">
          Sezon ve doluluk çarpanları gece gece; erken rezervasyon, uzun konaklama ve sadakat indirimleri toplam
          tutara sırayla uygulanır. {hotelId && "Otelde bir türün aktif kuralı varsa o tür için zincir kuralı uygulanmaz."}
        </p>
        {rules.length === 0 ? <Empty>Kural yok.</Empty> : <RuleTable rules={rules} editable />}
      </Card>
      {inherited && (
        <Card title="Zincirden gelen kurallar">
          {inherited.length === 0 ? (
            <Empty>Zincirin kuralı yok.</Empty>
          ) : (
            <RuleTable rules={inherited} overridden={ownTypes} />
          )}
        </Card>
      )}
      <Card title="Yeni kural">
        <ActionForm action={createPricingRule.bind(null, chainId, hotelId)} schema="pricingRule" submitLabel="Kural ekle" resetOnSuccess>
          <div className="grid gap-3 sm:grid-cols-3">
            <Select label="Tür" name="type" required options={Object.entries(RULE_LABELS)} defaultValue="SEASON" />
            <Field label="Çarpan" name="multiplier" required placeholder="ör. 1.25 veya 0.90" />
            <Field label="Eşik" name="threshold" type="number" min={0} hint="Sezon dışındaki türler için" />
            <Select label="Sezon başlangıcı" name="startMonth" options={MONTHS} />
            <Select label="Sezon bitişi" name="endMonth" options={MONTHS} />
          </div>
          <p className="text-xs text-slate-500">
            Eşik: doluluk için yüzde, erken rezervasyon için gün, uzun konaklama için gece, sadakat için tamamlanan
            konaklama sayısı.
          </p>
        </ActionForm>
      </Card>
    </div>
  );
}

function RuleTable({ rules, editable, overridden }: { rules: Rule[]; editable?: boolean; overridden?: Set<string> }) {
  return (
    <table className="table">
      <thead>
        <tr>
          <th>Tür</th>
          <th>Koşul</th>
          <th>Etki</th>
          <th>Durum</th>
          {editable && <th>Düzenle</th>}
        </tr>
      </thead>
      <tbody>
        {rules.map((r) => (
          <tr key={r.id}>
            <td>{RULE_LABELS[r.type]}</td>
            <td>
              {r.type === "SEASON"
                ? `${MONTH_LABELS[r.startMonth ?? ""] ?? "?"} – ${MONTH_LABELS[r.endMonth ?? ""] ?? "?"}`
                : `${r.threshold} ${RULE_THRESHOLD[r.type] ?? ""}`}
            </td>
            <td>
              ×{r.multiplier} ({formatMultiplier(r.multiplier)})
            </td>
            <td>
              {!r.active ? (
                <Badge>Pasif</Badge>
              ) : overridden?.has(r.type) ? (
                <Badge tone="warning">Otel kuralı geçerli</Badge>
              ) : (
                <Badge tone="success">Aktif</Badge>
              )}
            </td>
            {editable && (
              <td>
                <div className="flex flex-wrap items-end gap-2">
                  <ActionForm action={updateRuleMultiplier.bind(null, r.id)} schema="multiplier" submitLabel="Kaydet" variant="secondary" inline>
                    <input name="multiplier" defaultValue={r.multiplier} className="input w-24" aria-label="Çarpan" />
                  </ActionForm>
                  <ActionForm
                    action={setRuleActive.bind(null, r.id, !r.active)}
                    submitLabel={r.active ? "Pasifleştir" : "Etkinleştir"}
                    variant="secondary"
                  />
                </div>
              </td>
            )}
          </tr>
        ))}
      </tbody>
    </table>
  );
}

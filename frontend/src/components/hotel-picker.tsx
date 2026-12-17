import type { PanelHotel } from "@/lib/panel";

/** Resepsiyon sayfalarında otel seçimi; diğer sorgu değerleri korunur. */
export function HotelPicker({
  hotels,
  selected,
  action,
  extra = {},
}: {
  hotels: PanelHotel[];
  selected: string;
  action: string;
  extra?: Record<string, string | undefined>;
}) {
  if (hotels.length <= 1) return null;
  return (
    <form action={action} method="get" className="flex items-end gap-2">
      {Object.entries(extra).map(([k, v]) => (v ? <input key={k} type="hidden" name={k} value={v} /> : null))}
      <label className="field">
        <span className="field-label">Otel</span>
        <select name="otel" defaultValue={selected} className="input">
          {hotels.map((h) => (
            <option key={h.id} value={h.id}>
              {h.name} ({h.chainName})
            </option>
          ))}
        </select>
      </label>
      <button type="submit" className="btn btn-secondary">
        Göster
      </button>
    </form>
  );
}

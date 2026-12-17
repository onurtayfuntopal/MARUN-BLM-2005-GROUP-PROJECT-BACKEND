import Link from "next/link";
import type { ReactNode } from "react";
import { STATUS_LABELS } from "@/lib/format";

/** Etiketli form alanı. */
export function Field({
  label,
  name,
  type = "text",
  defaultValue,
  required,
  hint,
  className,
  ...rest
}: {
  label: string;
  name: string;
  type?: string;
  defaultValue?: string | number | null;
  required?: boolean;
  hint?: string;
  className?: string;
} & Omit<React.InputHTMLAttributes<HTMLInputElement>, "defaultValue">) {
  // İpucu etiketin dışında: alanın erişilebilir adı yalnızca etiket olsun.
  return (
    <div className={`field ${className ?? ""}`}>
      <label className="flex flex-col gap-1">
        <span className="field-label">
          {label}
          {required && <span aria-hidden="true"> *</span>}
        </span>
        <input
          name={name}
          type={type}
          defaultValue={defaultValue ?? undefined}
          required={required}
          className="input"
          {...rest}
        />
      </label>
      {hint && <span className="field-hint">{hint}</span>}
    </div>
  );
}

export function Select({
  label,
  name,
  options,
  defaultValue,
  required,
  className,
}: {
  label: string;
  name: string;
  options: ReadonlyArray<readonly [string, string]>;
  defaultValue?: string | null;
  required?: boolean;
  className?: string;
}) {
  return (
    <label className={`field ${className ?? ""}`}>
      <span className="field-label">
        {label}
        {required && <span aria-hidden="true"> *</span>}
      </span>
      <select name={name} defaultValue={defaultValue ?? ""} required={required} className="input">
        {!required && <option value="">—</option>}
        {options.map(([value, text]) => (
          <option key={value} value={value}>
            {text}
          </option>
        ))}
      </select>
    </label>
  );
}

export function Hidden({ name, value }: { name: string; value: string | number | null | undefined }) {
  return <input type="hidden" name={name} value={value ?? ""} />;
}

export function PageTitle({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <h1 className="text-2xl font-semibold">{title}</h1>
      {children}
    </div>
  );
}

export function Card({ title, children, className }: { title?: string; children: ReactNode; className?: string }) {
  return (
    <section className={`card ${className ?? ""}`}>
      {title && <h2 className="mb-3 text-lg font-semibold">{title}</h2>}
      {children}
    </section>
  );
}

export function Notice({ kind = "info", children }: { kind?: "info" | "error" | "success" | "warning"; children: ReactNode }) {
  return (
    <div role={kind === "error" ? "alert" : "status"} className={`alert alert-${kind}`}>
      {children}
    </div>
  );
}

const STATUS_STYLE: Record<string, string> = {
  PENDING: "badge-warning",
  CONFIRMED: "badge-success",
  CHECKED_IN: "badge-info",
  CHECKED_OUT: "badge-muted",
  CANCELLED: "badge-muted",
  NO_SHOW: "badge-error",
};

export function StatusBadge({ status }: { status: string }) {
  return <span className={`badge ${STATUS_STYLE[status] ?? "badge-muted"}`}>{STATUS_LABELS[status] ?? status}</span>;
}

export function Badge({ children, tone = "muted" }: { children: ReactNode; tone?: "muted" | "success" | "warning" | "error" | "info" }) {
  return <span className={`badge badge-${tone}`}>{children}</span>;
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="py-6 text-center text-sm text-slate-500">{children}</p>;
}

/** Sayfa numaralı liste gezinmesi; sayfalar 0'dan başlar. */
export function Pagination({
  page,
  totalPages,
  href,
}: {
  page: number;
  totalPages: number;
  href: (page: number) => string;
}) {
  if (totalPages <= 1) return null;
  return (
    <nav aria-label="Sayfalar" className="mt-4 flex items-center gap-3 text-sm">
      {page > 0 ? <Link href={href(page - 1)}>← Önceki</Link> : <span className="text-slate-400">← Önceki</span>}
      <span>
        Sayfa {page + 1} / {totalPages}
      </span>
      {page + 1 < totalPages ? (
        <Link href={href(page + 1)}>Sonraki →</Link>
      ) : (
        <span className="text-slate-400">Sonraki →</span>
      )}
    </nav>
  );
}

/** Basit sekme menüsü. */
export function Tabs({ items, active }: { items: { href: string; label: string; key: string }[]; active: string }) {
  return (
    <nav className="mb-6 flex flex-wrap gap-1 border-b border-slate-200">
      {items.map((item) => (
        <Link
          key={item.key}
          href={item.href}
          aria-current={item.key === active ? "page" : undefined}
          className={`-mb-px border-b-2 px-3 py-2 text-sm ${
            item.key === active
              ? "border-teal-700 font-medium text-teal-800"
              : "border-transparent text-slate-600 hover:text-slate-900"
          }`}
        >
          {item.label}
        </Link>
      ))}
    </nav>
  );
}

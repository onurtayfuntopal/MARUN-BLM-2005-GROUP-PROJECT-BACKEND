"use client";

import { startTransition, useActionState, useEffect, useRef, useState, type ReactNode } from "react";
import { formValues, initialState, type ActionState } from "@/lib/form";
import { schemas, type SchemaName } from "@/lib/schemas";

type Props = {
  action: (state: ActionState, data: FormData) => Promise<ActionState>;
  /** Gönderimden önce tarayıcıda çalışan, sunucudakiyle aynı şema. */
  schema?: SchemaName;
  submitLabel: string;
  /** Verilirse gönderimden önce onay sorulur. */
  confirm?: string;
  /** Başarıdan sonra alanlar temizlensin mi. */
  resetOnSuccess?: boolean;
  variant?: "primary" | "secondary" | "danger";
  /** Alanlar ve düğme tek satırda. */
  inline?: boolean;
  className?: string;
  testId?: string;
  children?: ReactNode;
};

const BUTTON: Record<NonNullable<Props["variant"]>, string> = {
  primary: "btn btn-primary",
  secondary: "btn btn-secondary",
  danger: "btn btn-danger",
};

/**
 * Server Action'a bağlı form. Form, React'ın otomatik sıfırlamasını önlemek için elle gönderilir; böylece
 * hata durumunda girilen değerler kaybolmaz.
 */
export function ActionForm({
  action,
  schema,
  submitLabel,
  confirm,
  resetOnSuccess,
  variant = "primary",
  inline,
  className,
  testId,
  children,
}: Props) {
  const [state, dispatch, pending] = useActionState(action, initialState);
  const [clientProblems, setClientProblems] = useState<string[] | null>(null);
  const form = useRef<HTMLFormElement>(null);

  useEffect(() => {
    if (state.ok && resetOnSuccess) form.current?.reset();
  }, [state, resetOnSuccess]);

  function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    if (schema) {
      const result = schemas[schema].safeParse(formValues(data));
      if (!result.success) {
        setClientProblems(result.error.issues.map((i) => i.message));
        return;
      }
    }
    if (confirm && !window.confirm(confirm)) return;
    setClientProblems(null);
    startTransition(() => dispatch(data));
  }

  const problems = clientProblems ?? state.problems ?? [];
  const error = clientProblems ? "Girilen bilgileri kontrol edin." : state.error;

  return (
    <form ref={form} onSubmit={submit} className={className} data-testid={testId} noValidate>
      <div className={inline ? "flex flex-wrap items-end gap-2" : "space-y-3"}>
        {children}
        <div>
          <button type="submit" className={BUTTON[variant]} disabled={pending}>
            {pending ? "İşleniyor…" : submitLabel}
          </button>
        </div>
      </div>
      {!pending && error && (
        <div role="alert" className="alert alert-error mt-3">
          <p>{error}</p>
          {problems.length > 0 && (
            <ul className="mt-1 list-disc pl-5">
              {problems.map((p) => (
                <li key={p}>{p}</li>
              ))}
            </ul>
          )}
        </div>
      )}
      {!pending && !error && state.ok && state.message && (
        <p role="status" className="alert alert-success mt-3">
          {state.message}
        </p>
      )}
      {!pending && state.ok && state.secret && (
        <p role="status" className="alert alert-info mt-3">
          {state.secret}
        </p>
      )}
    </form>
  );
}

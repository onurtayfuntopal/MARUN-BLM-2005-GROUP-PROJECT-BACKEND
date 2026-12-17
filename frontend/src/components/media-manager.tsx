"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";

type Image = { id: string; url: string; cover: boolean; sortOrder: number };
type Result = { ok?: boolean; message?: string; error?: string };

/**
 * Görsel listesi, yükleme, sıralama, kapak ve silme. Yükleme Route Handler'a gider (dosya Server Action'ın
 * 1 MB sınırını aşabilir); diğer işlemler Server Action'dır.
 */
export function MediaManager({
  title,
  kind,
  ownerId,
  images,
  setCover,
  remove,
  reorder,
}: {
  title: string;
  kind: "hotel" | "roomType";
  ownerId: string;
  images: Image[];
  setCover: (mediaId: string) => Promise<Result>;
  remove: (mediaId: string) => Promise<Result>;
  reorder: (owner: { kind: "hotel" | "roomType"; id: string }, order: string[]) => Promise<Result>;
}) {
  const router = useRouter();
  const [pending, startTransition] = useTransition();
  const [result, setResult] = useState<Result | null>(null);
  const sorted = [...images].sort((a, b) => a.sortOrder - b.sortOrder);

  function upload(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const file = (form.elements.namedItem("file") as HTMLInputElement).files?.[0];
    if (!file) {
      setResult({ error: "Bir görsel seçin." });
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      setResult({ error: "Görsel en fazla 5 MB olabilir." });
      return;
    }
    const data = new FormData();
    data.set("file", file);
    startTransition(async () => {
      const response = await fetch(`/api/media/${kind}/${ownerId}`, { method: "POST", body: data });
      const body = (await response.json().catch(() => ({ error: "Yükleme başarısız." }))) as Result;
      setResult(body);
      if (response.ok) {
        form.reset();
        router.refresh();
      }
    });
  }

  function act(operation: () => Promise<Result>) {
    startTransition(async () => setResult(await operation()));
  }

  function move(index: number, delta: number) {
    const order = sorted.map((i) => i.id);
    const [item] = order.splice(index, 1);
    order.splice(index + delta, 0, item);
    act(() => reorder({ kind, id: ownerId }, order));
  }

  return (
    <section className="space-y-3" data-testid={`media-${kind}-${ownerId}`}>
      <h3 className="font-medium">{title}</h3>
      {sorted.length === 0 ? (
        <p className="text-sm text-slate-500">Görsel yok.</p>
      ) : (
        <ul className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          {sorted.map((image, index) => (
            <li key={image.id} className="rounded border border-slate-200 p-2 text-xs">
              {/* eslint-disable-next-line @next/next/no-img-element -- görseller MinIO'dan doğrudan gelir */}
              <img src={image.url} alt="" className="h-24 w-full rounded object-cover" />
              <div className="mt-2 flex flex-wrap items-center gap-1">
                {image.cover ? (
                  <span className="badge badge-success">Kapak</span>
                ) : (
                  <button type="button" className="btn btn-secondary btn-sm" disabled={pending} onClick={() => act(() => setCover(image.id))}>
                    Kapak yap
                  </button>
                )}
                <button type="button" className="btn btn-secondary btn-sm" disabled={pending || index === 0} onClick={() => move(index, -1)} aria-label="Öne al">
                  ←
                </button>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={pending || index === sorted.length - 1}
                  onClick={() => move(index, 1)}
                  aria-label="Arkaya al"
                >
                  →
                </button>
                <button
                  type="button"
                  className="btn btn-danger btn-sm"
                  disabled={pending}
                  onClick={() => window.confirm("Görsel silinsin mi?") && act(() => remove(image.id))}
                >
                  Sil
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
      <form onSubmit={upload} className="flex flex-wrap items-center gap-2">
        <input type="file" name="file" accept="image/jpeg,image/png,image/webp" className="text-sm" aria-label={`${title} için görsel`} />
        <button type="submit" className="btn btn-primary btn-sm" disabled={pending}>
          {pending ? "İşleniyor…" : "Yükle"}
        </button>
        <span className="text-xs text-slate-500">JPEG, PNG veya WebP; en fazla 5 MB, en fazla 10 görsel.</span>
      </form>
      {!pending && result?.error && (
        <p role="alert" className="alert alert-error">
          {result.error}
        </p>
      )}
      {!pending && result?.ok && result.message && (
        <p role="status" className="alert alert-success">
          {result.message}
        </p>
      )}
    </section>
  );
}

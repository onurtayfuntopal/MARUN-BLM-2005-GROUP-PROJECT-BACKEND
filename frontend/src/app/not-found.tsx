import Link from "next/link";

export default function NotFound() {
  return (
    <div className="mx-auto max-w-md py-16 text-center">
      <h1 className="text-2xl font-semibold">Sayfa bulunamadı</h1>
      <p className="mt-2 text-slate-600">Aradığınız kayıt yok ya da görme yetkiniz bulunmuyor.</p>
      <Link href="/" className="btn btn-primary mt-6">
        Ana sayfaya dön
      </Link>
    </div>
  );
}

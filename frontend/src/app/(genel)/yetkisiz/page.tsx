import Link from "next/link";
import { errorMessage } from "@/lib/errors";

export const metadata = { title: "Yetkisiz işlem" };

export default async function Unauthorized({ searchParams }: PageProps<"/yetkisiz">) {
  const { kod } = await searchParams;
  return (
    <div className="mx-auto max-w-md py-16 text-center">
      <h1 className="text-2xl font-semibold">Bu sayfaya erişiminiz yok</h1>
      <p className="mt-2 text-slate-600">{errorMessage(typeof kod === "string" ? kod : "FORBIDDEN")}</p>
      <Link href="/" className="btn btn-primary mt-6">
        Ana sayfaya dön
      </Link>
    </div>
  );
}

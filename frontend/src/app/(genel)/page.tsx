import { SearchForm } from "@/components/search-form";

export default function Home() {
  return (
    <div className="space-y-8">
      <section className="rounded-xl bg-gradient-to-br from-teal-800 to-teal-600 px-6 py-12 text-white">
        <h1 className="text-3xl font-semibold text-white">Konaklamanızı planlayın</h1>
        <p className="mt-2 max-w-xl text-teal-50">
          Zincirimizin otellerinde müsait odaları görün; fiyatın gece gece nasıl hesaplandığını rezervasyondan önce
          inceleyin.
        </p>
      </section>
      <SearchForm values={{}} />
    </div>
  );
}

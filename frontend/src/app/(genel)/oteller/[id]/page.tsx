import type { Metadata } from "next";
import Link from "next/link";
import { ActionForm } from "@/components/action-form";
import { PriceBreakdown } from "@/components/price";
import { readSearch, SearchForm, searchQuery } from "@/components/search-form";
import { Card, Field, Hidden, Notice } from "@/components/ui";
import { createReservation } from "@/lib/actions/reservations";
import { ApiError, api, call, load, type Schemas } from "@/lib/api/client";
import { currentUser, hasRole, isStaff } from "@/lib/auth/session";
import { errorMessage } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { schemas } from "@/lib/schemas";

type Image = Schemas["MediaImage"];

export async function generateMetadata({ params }: PageProps<"/oteller/[id]">): Promise<Metadata> {
  const { id } = await params;
  const detail = await (await api()).GET("/api/v1/hotels/{id}", { params: { path: { id } } });
  return { title: detail.data?.hotel.name ?? "Otel" };
}

export default async function HotelPage({ params, searchParams }: PageProps<"/oteller/[id]">) {
  const { id } = await params;
  const values = readSearch(await searchParams);
  const client = await api();
  const [detail, user] = await Promise.all([
    load(client.GET("/api/v1/hotels/{id}", { params: { path: { id } } })),
    currentUser(),
  ]);
  const { hotel } = detail;

  const parsed = schemas.search.safeParse({ ...values, city: hotel.city, guests: values.guests ?? "2" });
  let offers = new Map<string, Schemas["Offer"]>();
  let problem: string | null = null;
  if (parsed.success) {
    const { checkIn, checkOut, guests } = parsed.data;
    try {
      const list = await call(
        client.GET("/api/v1/availability", { params: { query: { hotelId: id, checkIn, checkOut, guests } } }),
      );
      offers = new Map(list.map((o) => [o.roomType.id, o]));
    } catch (error) {
      if (!(error instanceof ApiError)) throw error;
      problem = errorMessage(error.code, error.detail);
    }
  }
  const here = `/oteller/${id}?${searchQuery(values)}`;
  const customer = hasRole(user, "CUSTOMER");

  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm text-slate-500">
          {hotel.chainName} · {"★".repeat(hotel.starRating)}
        </p>
        <h1 className="text-2xl font-semibold">{hotel.name}</h1>
        <p className="text-slate-600">
          {hotel.address}, {hotel.city}
          {hotel.phone && ` · ${hotel.phone}`}
        </p>
        <p className="text-sm text-slate-500">
          Giriş {hotel.checkInTime?.slice(0, 5)} · Çıkış {hotel.checkOutTime?.slice(0, 5)}
        </p>
      </div>

      <Gallery images={detail.images} alt={hotel.name} />

      <SearchForm values={{ ...values, city: hotel.city }} action={`/oteller/${id}`} hideCity />
      {!parsed.success && (values.checkIn || values.checkOut) && (
        <Notice kind="error">{parsed.error.issues.map((i) => i.message).join(" ")}</Notice>
      )}
      {problem && <Notice kind="error">{problem}</Notice>}

      <div className="space-y-4">
        {detail.roomTypes.map(({ roomType, images }) => {
          const offer = offers.get(roomType.id);
          return (
            <Card key={roomType.id}>
              <div className="grid gap-4 md:grid-cols-[220px_1fr]">
                <Gallery images={images} alt={roomType.name} compact />
                <div>
                  <div className="flex flex-wrap items-baseline justify-between gap-2">
                    <h2 className="text-lg font-semibold">{roomType.name}</h2>
                    <span className="text-sm text-slate-500">
                      {roomType.capacity} kişilik · gecelik taban {formatMoney(roomType.basePrice)}
                    </span>
                  </div>
                  {roomType.description && <p className="mt-1 text-sm text-slate-600">{roomType.description}</p>}
                  {roomType.amenities.length > 0 && (
                    <p className="mt-1 text-xs text-slate-500">{roomType.amenities.join(" · ")}</p>
                  )}

                  {parsed.success && !offer && !problem && (
                    <p className="mt-3 text-sm text-slate-500">Bu tarihlerde müsait değil.</p>
                  )}
                  {offer && (
                    <div className="mt-4 grid gap-4 lg:grid-cols-[1fr_260px]" data-testid={`offer-${roomType.name}`}>
                      <PriceBreakdown
                        nights={offer.quote.nights}
                        subtotal={offer.quote.subtotal}
                        adjustments={offer.quote.adjustments}
                        total={offer.quote.total}
                      />
                      <div className="space-y-2">
                        <p className="text-sm text-slate-600">{offer.freeRooms} boş oda</p>
                        {customer ? (
                          <ActionForm action={createReservation} schema="reserve" submitLabel="Rezervasyon yap">
                            <Hidden name="roomTypeId" value={roomType.id} />
                            <Hidden name="checkIn" value={parsed.data!.checkIn} />
                            <Hidden name="checkOut" value={parsed.data!.checkOut} />
                            <Hidden name="guests" value={parsed.data!.guests} />
                            <Hidden name="expectedTotal" value={offer.quote.total} />
                            {!user?.phone && (
                              <Field label="Telefon" name="phone" type="tel" hint="İlk rezervasyonunuz için gerekli." />
                            )}
                          </ActionForm>
                        ) : isStaff(user) ? (
                          <p className="text-sm text-slate-500">
                            Misafir adına rezervasyon için <Link href="/panel/rezervasyonlar/yeni">paneli</Link> kullanın.
                          </p>
                        ) : (
                          <Link href={`/giris?next=${encodeURIComponent(here)}`} className="btn btn-primary">
                            Rezervasyon için giriş yapın
                          </Link>
                        )}
                      </div>
                    </div>
                  )}
                </div>
              </div>
            </Card>
          );
        })}
      </div>
    </div>
  );
}

function Gallery({ images, alt, compact }: { images: Image[]; alt: string; compact?: boolean }) {
  if (images.length === 0) {
    return compact ? <div className="h-36 rounded-md bg-slate-100" aria-hidden="true" /> : null;
  }
  const sorted = [...images].sort((a, b) => Number(b.cover) - Number(a.cover) || a.sortOrder - b.sortOrder);
  if (compact) {
    // eslint-disable-next-line @next/next/no-img-element -- görseller MinIO'dan doğrudan gelir
    return <img src={sorted[0].url} alt={alt} className="h-36 w-full rounded-md object-cover" />;
  }
  return (
    <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
      {sorted.slice(0, 4).map((image, i) => (
        // eslint-disable-next-line @next/next/no-img-element -- görseller MinIO'dan doğrudan gelir
        <img
          key={image.id}
          src={image.url}
          alt={i === 0 ? alt : ""}
          className={`h-40 w-full rounded-md object-cover ${i === 0 ? "col-span-2 row-span-2 h-full" : ""}`}
        />
      ))}
    </div>
  );
}

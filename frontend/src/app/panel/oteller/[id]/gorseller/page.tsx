import { HotelHeader } from "@/components/admin/hotel-header";
import { MediaManager } from "@/components/media-manager";
import { Card } from "@/components/ui";
import { deleteMedia, reorderMedia, setCover } from "@/lib/actions/admin";
import { api, load } from "@/lib/api/client";

export const metadata = { title: "Görseller" };

export default async function MediaAdmin({ params }: PageProps<"/panel/oteller/[id]/gorseller">) {
  const { id } = await params;
  const client = await api();
  const [{ header }, hotelImages, types] = await Promise.all([
    HotelHeader({ hotelId: id, active: "gorseller" }),
    load(client.GET("/api/v1/admin/hotels/{id}/media", { params: { path: { id } } })),
    load(client.GET("/api/v1/admin/hotels/{id}/room-types", { params: { path: { id } } })),
  ]);
  const typeImages = await Promise.all(
    types.map(async (t) => ({
      type: t,
      images: await load(client.GET("/api/v1/admin/room-types/{id}/media", { params: { path: { id: t.id } } })),
    })),
  );
  const handlers = { setCover, remove: deleteMedia, reorder: reorderMedia };

  return (
    <div className="space-y-6">
      {header}
      <Card>
        <MediaManager title="Otel görselleri" kind="hotel" ownerId={id} images={hotelImages} {...handlers} />
      </Card>
      {typeImages.map(({ type, images }) => (
        <Card key={type.id}>
          <MediaManager title={`${type.name} görselleri`} kind="roomType" ownerId={type.id} images={images} {...handlers} />
        </Card>
      ))}
    </div>
  );
}

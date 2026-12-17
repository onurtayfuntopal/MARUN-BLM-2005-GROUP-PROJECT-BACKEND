import { ActionForm } from "@/components/action-form";
import { HotelHeader } from "@/components/admin/hotel-header";
import { Badge, Card, Empty, Field, Select } from "@/components/ui";
import { changeRoomType, createRoom, setRoomStatus } from "@/lib/actions/admin";
import { api, load } from "@/lib/api/client";
import { ROOM_STATUS_LABELS } from "@/lib/format";

export const metadata = { title: "Odalar" };

export default async function RoomsAdmin({ params }: PageProps<"/panel/oteller/[id]/odalar">) {
  const { id } = await params;
  const client = await api();
  const [{ header }, rooms, types] = await Promise.all([
    HotelHeader({ hotelId: id, active: "odalar" }),
    load(client.GET("/api/v1/admin/hotels/{id}/rooms", { params: { path: { id } } })),
    load(client.GET("/api/v1/admin/hotels/{id}/room-types", { params: { path: { id } } })),
  ]);
  const typeOptions = types.map((t) => [t.id, t.name] as const);

  return (
    <div className="space-y-6">
      {header}
      <Card title={`Odalar (${rooms.length})`}>
        {rooms.length === 0 ? (
          <Empty>Henüz oda yok.</Empty>
        ) : (
          <table className="table" data-testid="rooms">
            <thead>
              <tr>
                <th>Oda</th>
                <th>Kat</th>
                <th>Tip</th>
                <th>Durum</th>
                <th>İşlem</th>
              </tr>
            </thead>
            <tbody>
              {rooms.map((room) => (
                <tr key={room.id}>
                  <td className="font-medium">{room.roomNumber}</td>
                  <td>{room.floor}</td>
                  <td>
                    <ActionForm action={changeRoomType.bind(null, room.id)} submitLabel="Değiştir" variant="secondary" inline>
                      <select name="roomTypeId" defaultValue={room.roomTypeId} className="input" aria-label={`Oda ${room.roomNumber} tipi`}>
                        {typeOptions.map(([value, label]) => (
                          <option key={value} value={value}>
                            {label}
                          </option>
                        ))}
                      </select>
                    </ActionForm>
                  </td>
                  <td>
                    <Badge tone={room.status === "ACTIVE" ? "success" : room.status === "OUT_OF_SERVICE" ? "warning" : "muted"}>
                      {ROOM_STATUS_LABELS[room.status]}
                    </Badge>
                  </td>
                  <td>
                    {room.status === "ACTIVE" && (
                      <ActionForm
                        action={setRoomStatus.bind(null, room.id, "OUT_OF_SERVICE")}
                        submitLabel="Bakıma al"
                        variant="secondary"
                        confirm={`Oda ${room.roomNumber} bakıma alınsın mı?`}
                      />
                    )}
                    {room.status === "OUT_OF_SERVICE" && (
                      <ActionForm action={setRoomStatus.bind(null, room.id, "ACTIVE")} submitLabel="Kullanıma aç" variant="secondary" />
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
        <p className="mt-3 text-xs text-slate-500">
          Süren veya gelecek rezervasyonu olan oda bakıma alınamaz ve tipi değiştirilemez; önce rezervasyonlar başka
          odaya taşınır.
        </p>
      </Card>
      <Card title="Oda ekle">
        {types.length === 0 ? (
          <Empty>Önce bir oda tipi ekleyin.</Empty>
        ) : (
          <ActionForm action={createRoom.bind(null, id)} schema="room" submitLabel="Ekle" resetOnSuccess>
            <div className="grid gap-3 sm:grid-cols-3">
              <Select label="Oda tipi" name="roomTypeId" required options={typeOptions} defaultValue={typeOptions[0][0]} />
              <Field label="Oda numarası" name="roomNumber" required maxLength={10} />
              <Field label="Kat" name="floor" type="number" defaultValue={1} required />
            </div>
          </ActionForm>
        )}
      </Card>
    </div>
  );
}

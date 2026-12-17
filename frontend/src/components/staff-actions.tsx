import { ActionForm } from "@/components/action-form";
import { checkIn, checkOut, markNoShow } from "@/lib/actions/reservations";
import type { Schemas } from "@/lib/api/client";
import { todayInTurkey } from "@/lib/format";

/** Resepsiyonun bir rezervasyonda o an yapabileceği işlemler. Kurallar Java'da; burada yalnızca uygun düğmeler gösterilir. */
export function FrontDeskButtons({ reservation: r }: { reservation: Schemas["ReservationView"] }) {
  const today = todayInTurkey();
  return (
    <div className="flex flex-wrap gap-2">
      {r.status === "CONFIRMED" && r.checkIn <= today && (
        <ActionForm action={checkIn.bind(null, r.id)} submitLabel="Check-in" testId={`check-in-${r.code}`} />
      )}
      {r.status === "CHECKED_IN" && (
        <ActionForm action={checkOut.bind(null, r.id)} submitLabel="Check-out" testId={`check-out-${r.code}`} />
      )}
      {r.status === "CONFIRMED" && r.checkIn < today && (
        <ActionForm
          action={markNoShow.bind(null, r.id)}
          submitLabel="Gelmedi"
          variant="secondary"
          confirm="Misafir gelmedi olarak işaretlensin mi? İlk gece ücreti kesilir."
        />
      )}
    </div>
  );
}

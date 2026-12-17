import { HotelHeader } from "@/components/admin/hotel-header";
import { StaffSection } from "@/components/admin/staff-section";
import { api, load } from "@/lib/api/client";
import { hasRole } from "@/lib/auth/session";
import { panelContext } from "@/lib/panel";

export const metadata = { title: "Otel personeli" };

export default async function HotelStaff({ params }: PageProps<"/panel/oteller/[id]/personel">) {
  const { id } = await params;
  const [{ hotel, header }, context, users] = await Promise.all([
    HotelHeader({ hotelId: id, active: "personel" }),
    panelContext(),
    (async () => load((await api()).GET("/api/v1/admin/users")))(),
  ]);
  const chainLevel =
    hasRole(context.user, "SUPER_ADMIN") ||
    context.user.roles.some((g) => g.role === "CHAIN_ADMIN" && g.chainId === hotel.chainId);
  return (
    <div>
      {header}
      <StaffSection
        users={users}
        belongs={(g) => g.hotelId === id}
        roles={chainLevel ? ["HOTEL_MANAGER", "RECEPTIONIST"] : ["RECEPTIONIST"]}
        scopeId={id}
        canDisable={hasRole(context.user, "SUPER_ADMIN")}
        currentUserId={context.user.id}
      />
    </div>
  );
}

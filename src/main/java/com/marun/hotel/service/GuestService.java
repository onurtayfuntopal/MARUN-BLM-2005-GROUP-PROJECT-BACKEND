package com.marun.hotel.service;

import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.guest.Guest;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.GuestRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.AccessPolicy;
import com.marun.hotel.security.CurrentUser;
import com.marun.hotel.security.Permission;
import com.marun.hotel.security.Target;
import com.marun.hotel.service.Views.GuestView;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Misafir kayıtları zincire aittir. Misafir, e-postası aynı diye bir hesaba otomatik bağlanmaz: e-posta
 * doğrulanmadığı için başkasının geçmişi görünebilirdi. Eşleştirmeyi personel, kimlik kontrolünden sonra yapar.
 */
@Service
@Transactional
public class GuestService {

    private final GuestRepository guests;
    private final UserAccountRepository users;
    private final Loader load;
    private final AccessPolicy policy;

    public GuestService(GuestRepository guests, UserAccountRepository users, Loader load, AccessPolicy policy) {
        this.guests = guests;
        this.users = users;
        this.load = load;
        this.policy = policy;
    }

    public GuestView create(CurrentUser actor, UUID chainId, String fullName, String email, String phone) {
        HotelChain chain = load.chain(chainId);
        policy.require(actor, Permission.GUEST_MANAGE, Target.chain(chain.getId()));
        return Views.guest(guests.save(new Guest(chain, fullName, email, phone)));
    }

    public GuestView update(CurrentUser actor, UUID guestId, String fullName, String email, String phone) {
        Guest guest = authorized(actor, guestId);
        guest.changeContact(fullName, email, phone);
        return Views.guest(guest);
    }

    @Transactional(readOnly = true)
    public List<GuestView> searchByEmail(CurrentUser actor, UUID chainId, String email) {
        policy.require(actor, Permission.GUEST_MANAGE, Target.chain(load.chain(chainId).getId()));
        return guests.findByChainAndEmail(chainId, email == null ? "" : email.strip()).stream()
                .map(Views::guest).toList();
    }

    /** Personel, kimlik kontrolünden sonra misafir kaydını müşterinin hesabına bağlar. */
    public GuestView linkAccount(CurrentUser actor, UUID guestId, UUID userId) {
        Guest guest = authorized(actor, guestId);
        UserAccount user = users.findById(userId).filter(UserAccount::isActive)
                .orElseThrow(() -> DomainException.notFound("Kullanıcı"));
        guests.findByChainIdAndUserId(guest.getChain().getId(), userId)
                .filter(other -> !other.equals(guest))
                .ifPresent(other -> {
                    throw DomainException.invalid("Bu hesabın bu zincirde zaten bir misafir kaydı var");
                });
        guest.linkAccount(user);
        return Views.guest(guest);
    }

    /** Personel hesabın e-postasını müşteriden öğrenir; kimliği bilmesi gerekmez. */
    public GuestView linkAccountByEmail(CurrentUser actor, UUID guestId, String email) {
        authorized(actor, guestId);
        UserAccount user = users.findByEmail(email == null ? "" : email.strip())
                .orElseThrow(() -> DomainException.notFound("Kullanıcı"));
        return linkAccount(actor, guestId, user.getId());
    }

    /** Müşterinin zincirdeki misafir kaydı; yoksa hesabından oluşturulur. */
    Guest forAccount(HotelChain chain, UserAccount user, String phone) {
        return guests.findByChainIdAndUserId(chain.getId(), user.getId()).orElseGet(() -> {
            String contact = phone != null && !phone.isBlank() ? phone : user.getPhone();
            if (contact == null || contact.isBlank()) {
                throw DomainException.invalid("Rezervasyon için telefon numarası gerekli");
            }
            return guests.saveAndFlush(Guest.forAccount(chain, user, contact));
        });
    }

    private Guest authorized(CurrentUser actor, UUID guestId) {
        Guest guest = load.guest(guestId);
        policy.require(actor, Permission.GUEST_MANAGE, Target.chain(guest.getChain().getId()));
        return guest;
    }
}

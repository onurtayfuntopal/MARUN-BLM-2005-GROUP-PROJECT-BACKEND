package com.marun.hotel.domain.guest;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import com.marun.hotel.domain.hotel.HotelChain;
import com.marun.hotel.domain.identity.UserAccount;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;

/**
 * Zincire ait misafir kaydı. Hesabı olmayan misafirler de olabilir;
 * zincirler birbirinin misafirini görmez.
 */
@Entity
public class Guest extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private HotelChain chain;

    @ManyToOne(fetch = FetchType.LAZY)
    private UserAccount user;

    private String fullName;
    private String email;
    private String phone;

    protected Guest() {
    }

    public Guest(HotelChain chain, String fullName, String email, String phone) {
        this.chain = Checks.required(chain, "Zincir boş olamaz");
        changeContact(fullName, email, phone);
    }

    /**
     * Hesabı olan müşterinin bu zincirdeki ilk rezervasyonunda kullanılır.
     * Hesapta telefon zorunlu olmadığı, misafirde zorunlu olduğu için ayrıca istenir.
     */
    public static Guest forAccount(HotelChain chain, UserAccount user, String phone) {
        Checks.required(user, "Kullanıcı boş olamaz");
        Guest guest = new Guest(chain, user.getFullName(), user.getEmail(), phone);
        guest.user = user;
        return guest;
    }

    public void changeContact(String fullName, String email, String phone) {
        this.fullName = Checks.text(fullName, 150, "Ad soyad");
        this.email = Checks.text(email, 254, "E-posta");
        this.phone = Checks.text(phone, 30, "Telefon");
    }

    /**
     * Kayıt, e-posta eşleşti diye otomatik bağlanmaz; personel kimliği kontrol ettikten sonra bağlar.
     */
    public void linkAccount(UserAccount user) {
        Checks.required(user, "Kullanıcı boş olamaz");
        if (this.user != null && !this.user.equals(user)) {
            throw DomainException.invalid("Misafir kaydı başka bir hesaba bağlı");
        }
        this.user = user;
    }

    public boolean belongsTo(HotelChain chain) {
        return this.chain.equals(chain);
    }

    public HotelChain getChain() {
        return chain;
    }

    public UserAccount getUser() {
        return user;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }
}

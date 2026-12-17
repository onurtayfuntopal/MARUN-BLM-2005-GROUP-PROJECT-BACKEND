package com.marun.hotel.domain.identity;

import com.marun.hotel.domain.common.BaseEntity;
import com.marun.hotel.domain.common.Checks;
import com.marun.hotel.domain.common.DomainException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Sisteme giriş yapan hesap. Şifre burada yalnızca hash olarak durur; hash'i Faz 4'teki güvenlik katmanı üretir. */
@Entity
public class UserAccount extends BaseEntity {

    private String email;
    private String passwordHash;
    private String fullName;
    private String phone;

    @Enumerated(EnumType.STRING)
    private AccountStatus status = AccountStatus.ACTIVE;

    private boolean mustChangePassword;

    protected UserAccount() {
    }

    public UserAccount(String email, String passwordHash, String fullName) {
        changeEmail(email);
        this.passwordHash = Checks.text(passwordHash, 100, "Şifre");
        changeProfile(fullName, null);
    }

    public void changeEmail(String email) {
        String value = Checks.text(email, 254, "E-posta");
        if (!value.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw DomainException.invalid("E-posta adresi geçersiz");
        }
        this.email = value;
    }

    public void changeProfile(String fullName, String phone) {
        this.fullName = Checks.text(fullName, 150, "Ad soyad");
        this.phone = Checks.optionalText(phone, 30, "Telefon");
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = Checks.text(passwordHash, 100, "Şifre");
        mustChangePassword = false;
    }

    /** Personel hesabı geçici şifreyle açılır; ilk girişte değiştirilmesi gerekir. */
    public void requirePasswordChange() {
        mustChangePassword = true;
    }

    public void disable() {
        status = AccountStatus.DISABLED;
    }

    public void enable() {
        status = AccountStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }
}

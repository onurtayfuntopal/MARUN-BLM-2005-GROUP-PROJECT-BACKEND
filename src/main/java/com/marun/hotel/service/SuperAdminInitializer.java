package com.marun.hotel.service;

import com.marun.hotel.domain.identity.Role;
import com.marun.hotel.domain.identity.RoleAssignment;
import com.marun.hotel.domain.identity.UserAccount;
import com.marun.hotel.persistence.RoleAssignmentRepository;
import com.marun.hotel.persistence.UserAccountRepository;
import com.marun.hotel.security.PasswordPolicy;
import com.marun.hotel.security.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sistemde hiç süper admin yoksa, açılışta {@code SUPER_ADMIN_EMAIL} ve {@code SUPER_ADMIN_PASSWORD} ile ilkini
 * oluşturur. Süper admin varsa hiçbir şey yapmaz; değişkenler sonradan kaldırılabilir.
 */
@Component
public class SuperAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminInitializer.class);

    private final UserAccountRepository users;
    private final RoleAssignmentRepository roles;
    private final PasswordPolicy passwords;
    private final SecurityProperties properties;

    public SuperAdminInitializer(UserAccountRepository users, RoleAssignmentRepository roles,
                                 PasswordPolicy passwords, SecurityProperties properties) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (roles.countByRole(Role.SUPER_ADMIN) > 0) {
            return;
        }
        String email = properties.superAdminEmail();
        String password = properties.superAdminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.warn("Sistemde süper admin yok. Oluşturmak için SUPER_ADMIN_EMAIL ve SUPER_ADMIN_PASSWORD verin.");
            return;
        }
        UserAccount user = users.findByEmail(email.strip())
                .orElseGet(() -> users.save(new UserAccount(email.strip(), passwords.hash(password), "Süper Admin")));
        roles.save(RoleAssignment.superAdmin(user));
        log.info("İlk süper admin oluşturuldu: {}", user.getEmail());
    }
}

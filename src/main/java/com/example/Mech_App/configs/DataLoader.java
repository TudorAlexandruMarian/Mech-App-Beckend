package com.example.Mech_App.configs;

import com.example.Mech_App.bo.Client;
import com.example.Mech_App.bo.User;
import com.example.Mech_App.enums.UserRole;
import com.example.Mech_App.repositories.ClientRepository;
import com.example.Mech_App.repositories.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class DataLoader implements CommandLineRunner {

    /** Credentials that used to be hard-coded (and shown on the login page): never acceptable in production. */
    static final String LEGACY_ADMIN_EMAIL = "admin@mech.local";
    static final String LEGACY_ADMIN_PASSWORD = "Admin123!";
    private static final int MIN_PROD_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final ClientRepository clientRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean prod;
    private final String bootstrapEmail;
    private final String bootstrapPassword;

    public DataLoader(UserRepository userRepository,
                      ClientRepository clientRepository,
                      PasswordEncoder passwordEncoder,
                      Environment environment,
                      @Value("${app.bootstrap-admin.email:}") String bootstrapEmail,
                      @Value("${app.bootstrap-admin.password:}") String bootstrapPassword) {
        this.userRepository = userRepository;
        this.clientRepository = clientRepository;
        this.passwordEncoder = passwordEncoder;
        this.prod = environment.acceptsProfiles(Profiles.of("prod"));
        this.bootstrapEmail = bootstrapEmail == null ? "" : bootstrapEmail.trim();
        this.bootstrapPassword = bootstrapPassword == null ? "" : bootstrapPassword;
    }

    @Override
    public void run(String... args) {
        createBootstrapAdmin();
        if (prod) {
            lockLegacyDefaultAdmin();
        }
        migrateClientsWithoutUser();
    }

    /** Creates the configured admin if it does not exist yet. Never changes an existing account. */
    private void createBootstrapAdmin() {
        if (bootstrapEmail.isBlank() || bootstrapPassword.isBlank()) {
            if (userRepository.findAll().stream().noneMatch(u -> u.getRole() == UserRole.ADMIN)) {
                log.warn("No admin account exists and BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD are not set: nobody can log in as admin.");
            }
            return;
        }
        if (userRepository.findByEmail(bootstrapEmail).isPresent()) {
            return;
        }
        if (prod && (bootstrapPassword.length() < MIN_PROD_PASSWORD_LENGTH || LEGACY_ADMIN_PASSWORD.equals(bootstrapPassword))) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least " + MIN_PROD_PASSWORD_LENGTH
                    + " characters and must not be the old default password.");
        }
        User admin = new User();
        admin.setEmail(bootstrapEmail);
        admin.setPasswordHash(passwordEncoder.encode(bootstrapPassword));
        admin.setRole(UserRole.ADMIN);
        userRepository.save(admin);
        log.info("Created admin account {}", bootstrapEmail);
    }

    /**
     * Data copied from a development database may still contain admin@mech.local / Admin123!,
     * which was public. In production that account is locked (password removed) as soon as
     * another admin exists, so the workshop cannot be taken over with the old default.
     */
    private void lockLegacyDefaultAdmin() {
        userRepository.findByEmail(LEGACY_ADMIN_EMAIL)
                .filter(u -> u.getPasswordHash() != null && passwordEncoder.matches(LEGACY_ADMIN_PASSWORD, u.getPasswordHash()))
                .ifPresent(legacy -> {
                    boolean otherAdminExists = userRepository.findAll().stream()
                            .anyMatch(u -> u.getRole() == UserRole.ADMIN
                                    && !u.getId().equals(legacy.getId())
                                    && u.getPasswordHash() != null);
                    if (otherAdminExists) {
                        legacy.setPasswordHash(null);
                        userRepository.save(legacy);
                        log.warn("Locked {}: it still used the public default password.", LEGACY_ADMIN_EMAIL);
                    } else {
                        log.error("{} still uses the public default password and is the only admin. "
                                + "Set BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD and restart.", LEGACY_ADMIN_EMAIL);
                    }
                });
    }

    /** Creates the login user for clients that have a phone but no user yet ("phone-identifier"). */
    private void migrateClientsWithoutUser() {
        List<Client> clients = clientRepository.findAll();
        for (Client c : clients) {
            if (c.getPhoneNumber() != null && !c.getPhoneNumber().isBlank()
                    && userRepository.findByClientId(c.getId()).isEmpty()) {
                User u = new User();
                String stored = c.getIdentifier() != null && !c.getIdentifier().isBlank()
                        ? c.getPhoneNumber() + "-" + c.getIdentifier()
                        : c.getPhoneNumber();
                u.setPhoneNumber(stored);
                u.setRole(UserRole.CLIENT);
                u.setClientId(c.getId());
                u.setPasswordHash(null);
                userRepository.save(u);
            }
        }
    }
}

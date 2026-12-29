package com.platform.inventory.auth;

import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds one test account per RBAC role ONLY when running in the 'dev' or opt-in 'demo' profile.
 * Never active in 'prod'. Password comes strictly from env/config (never hardcoded).
 */
@Component
@Profile({"dev", "demo"})
public class DevUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevUserSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String devSeedPassword;

    public DevUserSeeder(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.auth.dev-seed-password}") String devSeedPassword) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.devSeedPassword = devSeedPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (devSeedPassword == null || devSeedPassword.isBlank()) {
            log.warn("Skipping seed accounts because DEMO_USER_PASSWORD / DEV_SEED_PASSWORD is empty.");
            return;
        }
        List<SeedAccount> accounts = List.of(
                new SeedAccount("admin@chainpulse.local", "Aarav Admin", "ADMIN"),
                new SeedAccount("warehouse@chainpulse.local", "Maya Manager", "WAREHOUSE_MANAGER"),
                new SeedAccount("procurement@chainpulse.local", "Priya Procurement", "PROCUREMENT"),
                new SeedAccount("analyst@chainpulse.local", "Rohan Analyst", "ANALYST")
        );

        int createdCount = 0;
        for (SeedAccount account : accounts) {
            if (userRepository.existsByEmailIgnoreCase(account.email())) {
                continue;
            }
            Role role = roleRepository.findByName(account.roleName())
                    .orElseThrow(() -> new IllegalStateException("Missing seeded role: " + account.roleName()));
            userRepository.save(new User(
                    account.email(),
                    passwordEncoder.encode(devSeedPassword),
                    account.fullName(),
                    Set.of(role)
            ));
            createdCount++;
        }
        if (createdCount > 0) {
            log.info("Seeded {} local dev accounts (dev profile only).", createdCount);
        }
    }

    private record SeedAccount(String email, String fullName, String roleName) {
    }
}

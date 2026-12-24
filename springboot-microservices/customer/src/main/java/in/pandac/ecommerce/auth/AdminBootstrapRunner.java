package in.pandac.ecommerce.auth;

import in.pandac.ecommerce.customer.Customer;
import in.pandac.ecommerce.customer.CustomerRepository;
import in.pandac.ecommerce.customer.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapRunner implements ApplicationRunner {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.bootstrap-email:}")
    private String adminEmail;

    @Value("${app.admin.bootstrap-password:}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.info("Admin bootstrap skipped: ADMIN_BOOTSTRAP_EMAIL/PASSWORD not configured.");
            return;
        }
        String normalizedEmail = adminEmail.trim().toLowerCase();
        var existing = customerRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existing.isPresent()) {
            log.info("Admin bootstrap skipped: account already exists for configured admin email.");
            return;
        }
        if (customerRepository.existsByRole(Role.ADMIN)) {
            log.info("Admin bootstrap skipped: an ADMIN account already exists.");
            return;
        }
        Instant now = Instant.now();
        Customer admin = Customer.builder()
                .firstname("V DigitaL SpacE")
                .lastname("Admin")
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .role(Role.ADMIN)
                .emailVerified(true)
                .emailVerifiedAt(now)
                .createdDate(now)
                .lastModifiedDate(now)
                .build();
        customerRepository.save(admin);
        log.info("Initial ADMIN account bootstrapped from environment configuration.");
    }
}

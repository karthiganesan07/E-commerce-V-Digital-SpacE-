package in.pandac.ecommerce.customer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Non-destructive additive backfill runner for existing MongoDB customer records:
 * 1) Preserves access for pre-existing accounts by setting emailVerified=true where absent.
 * 2) Migrates single legacy address into saved addresses[] while retaining legacy address intact.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CustomerPhaseBMigrationRunner implements ApplicationRunner {

    private final CustomerRepository customerRepository;

    @Override
    public void run(ApplicationArguments args) {
        List<Customer> customers = customerRepository.findAll();
        int verifiedUpdated = 0;
        int addressMigrated = 0;
        Instant now = Instant.now();

        for (Customer customer : customers) {
            boolean dirty = false;
            if (customer.getEmailVerified() == null) {
                customer.setEmailVerified(Boolean.TRUE);
                if (customer.getEmailVerifiedAt() == null) {
                    customer.setEmailVerifiedAt(customer.getCreatedDate() != null ? customer.getCreatedDate() : now);
                }
                dirty = true;
                verifiedUpdated++;
            }
            if ((customer.getAddresses() == null || customer.getAddresses().isEmpty())
                    && CustomerMapper.hasAnyAddressField(customer.getAddress())) {
                String fullName = ((customer.getFirstname() != null ? customer.getFirstname().trim() : "")
                        + " " + (customer.getLastname() != null ? customer.getLastname().trim() : "")).trim();
                List<SavedAddress> list = new ArrayList<>();
                list.add(SavedAddress.builder()
                        .id(UUID.randomUUID().toString())
                        .label("HOME")
                        .recipientName(fullName.isEmpty() ? "Customer" : fullName)
                        .street(customer.getAddress().getStreet())
                        .houseNumber(customer.getAddress().getHouseNumber())
                        .zipCode(customer.getAddress().getZipCode())
                        .country("India")
                        .isDefault(true)
                        .build());
                customer.setAddresses(list);
                dirty = true;
                addressMigrated++;
            }
            if (dirty) {
                customerRepository.save(customer);
            }
        }
        if (verifiedUpdated > 0 || addressMigrated > 0) {
            log.info("Customer Phase B non-destructive backfill complete verifiedUpdated={} addressMigrated={}",
                    verifiedUpdated, addressMigrated);
        }
    }
}

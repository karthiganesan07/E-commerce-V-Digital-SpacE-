package in.pandac.ecommerce.customer;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Component
public class CustomerMapper {

    public Customer toCustomer(CustomerRequest request) {
        if (request == null) {
            return null;
        }
        String normalizedEmail = request.email() != null ? request.email().trim().toLowerCase() : null;
        Instant now = Instant.now();
        List<SavedAddress> initialAddresses = new ArrayList<>();
        if (request.address() != null && hasAnyAddressField(request.address())) {
            String fullName = ((request.firstname() != null ? request.firstname().trim() : "")
                    + " " + (request.lastname() != null ? request.lastname().trim() : "")).trim();
            initialAddresses.add(SavedAddress.builder()
                    .id("legacy-default")
                    .label("HOME")
                    .recipientName(fullName.isEmpty() ? "Customer" : fullName)
                    .street(request.address().getStreet())
                    .houseNumber(request.address().getHouseNumber())
                    .zipCode(request.address().getZipCode())
                    .country("India")
                    .isDefault(true)
                    .build());
        }
        return Customer.builder()
                .id(request.id())
                .firstname(request.firstname() != null ? request.firstname().trim() : null)
                .lastname(request.lastname() != null ? request.lastname().trim() : null)
                .email(normalizedEmail)
                .address(request.address())
                .addresses(initialAddresses)
                .role(Role.CUSTOMER)
                .emailVerified(Boolean.TRUE)
                .emailVerifiedAt(now)
                .createdDate(now)
                .lastModifiedDate(now)
                .build();
    }

    public CustomerResponse fromCustomer(Customer customer) {
        if (customer == null) {
            return null;
        }
        List<SavedAddress> resolvedAddresses = resolveAddressesView(customer);
        return new CustomerResponse(
                customer.getId(),
                customer.getFirstname(),
                customer.getLastname(),
                customer.getEmail(),
                customer.getAddress(),
                customer.getRole() != null ? customer.getRole() : Role.CUSTOMER,
                customer.isEffectivelyEmailVerified(),
                customer.getEmailVerifiedAt(),
                resolvedAddresses
        );
    }

    public static List<SavedAddress> resolveAddressesView(Customer customer) {
        if (customer.getAddresses() != null && !customer.getAddresses().isEmpty()) {
            return List.copyOf(customer.getAddresses());
        }
        if (customer.getAddress() != null && hasAnyAddressField(customer.getAddress())) {
            String fullName = ((customer.getFirstname() != null ? customer.getFirstname().trim() : "")
                    + " " + (customer.getLastname() != null ? customer.getLastname().trim() : "")).trim();
            return List.of(SavedAddress.builder()
                    .id("legacy-default")
                    .label("HOME")
                    .recipientName(fullName.isEmpty() ? "Customer" : fullName)
                    .street(customer.getAddress().getStreet())
                    .houseNumber(customer.getAddress().getHouseNumber())
                    .zipCode(customer.getAddress().getZipCode())
                    .country("India")
                    .isDefault(true)
                    .build());
        }
        return List.of();
    }

    public static boolean hasAnyAddressField(Address addr) {
        if (addr == null) return false;
        return (addr.getStreet() != null && !addr.getStreet().isBlank())
                || (addr.getHouseNumber() != null && !addr.getHouseNumber().isBlank())
                || (addr.getZipCode() != null && !addr.getZipCode().isBlank());
    }
}

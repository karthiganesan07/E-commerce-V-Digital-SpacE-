package in.pandac.ecommerce.customer;

import java.time.Instant;
import java.util.List;

public record CustomerResponse(
        String id,
        String firstname,
        String lastname,
        String email,
        Address address,
        Role role,
        Boolean emailVerified,
        Instant emailVerifiedAt,
        List<SavedAddress> addresses
) {
    public CustomerResponse(
            String id,
            String firstname,
            String lastname,
            String email,
            Address address,
            Role role
    ) {
        this(id, firstname, lastname, email, address, role, Boolean.TRUE, null, List.of());
    }
}

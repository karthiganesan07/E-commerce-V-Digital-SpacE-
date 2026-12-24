package in.pandac.ecommerce.customer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerResponse(
        String id,
        String firstname,
        String lastname,
        String email,
        AddressDto address,
        String role,
        Boolean emailVerified
) {
    public CustomerResponse(
            String id,
            String firstname,
            String lastname,
            String email
    ) {
        this(id, firstname, lastname, email, null, "CUSTOMER", true);
    }

    public CustomerResponse(
            String id,
            String firstname,
            String lastname,
            String email,
            AddressDto address,
            String role
    ) {
        this(id, firstname, lastname, email, address, role, true);
    }

    public boolean isEffectivelyEmailVerified() {
        return !Boolean.FALSE.equals(emailVerified);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressDto(
            String street,
            String houseNumber,
            String zipCode
    ) {
    }
}

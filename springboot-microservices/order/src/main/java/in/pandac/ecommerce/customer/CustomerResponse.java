package in.pandac.ecommerce.customer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerResponse(
        String id,
        String firstname,
        String lastname,
        String email,
        AddressDto address,
        String role
) {
    public CustomerResponse(String id, String firstname, String lastname, String email) {
        this(id, firstname, lastname, email, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AddressDto(
            String street,
            String houseNumber,
            String zipCode
    ) {}
}

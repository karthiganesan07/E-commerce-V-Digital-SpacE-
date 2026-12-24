package in.pandac.ecommerce.order;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ShippingAddress(
        String street,
        String houseNumber,
        String zipCode,
        String fullName,
        String phone,
        String city,
        String state,
        String country,
        String landmark
) {
    public ShippingAddress(String street, String houseNumber, String zipCode) {
        this(street, houseNumber, zipCode, null, null, null, null, null, null);
    }
}

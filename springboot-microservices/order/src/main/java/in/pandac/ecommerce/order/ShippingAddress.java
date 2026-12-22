package in.pandac.ecommerce.order;

public record ShippingAddress(
        String street,
        String houseNumber,
        String zipCode
) {
}

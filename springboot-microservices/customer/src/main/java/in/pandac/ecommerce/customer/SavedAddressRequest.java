package in.pandac.ecommerce.customer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SavedAddressRequest(
        @Size(max = 20, message = "Label must not exceed 20 characters")
        String label,

        @NotBlank(message = "Recipient name is required")
        @Size(max = 120, message = "Recipient name must not exceed 120 characters")
        String recipientName,

        @NotBlank(message = "Phone number is required")
        @Pattern(
                regexp = "^(\\+91[-\\s]?)?[6-9]\\d{9}$",
                message = "Enter a valid 10-digit Indian mobile number"
        )
        String phone,

        @NotBlank(message = "Address line 1 is required")
        @Size(max = 250, message = "Address line 1 must not exceed 250 characters")
        String street,

        @Size(max = 250, message = "Address line 2 must not exceed 250 characters")
        String addressLine2,

        @Size(max = 64, message = "House/Flat number must not exceed 64 characters")
        String houseNumber,

        @NotBlank(message = "City is required")
        @Size(max = 100, message = "City must not exceed 100 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100, message = "State must not exceed 100 characters")
        String state,

        @NotBlank(message = "GST state code is required")
        @Pattern(
                regexp = "^(0[1-9]|[12][0-9]|3[0-8]|97)$",
                message = "State code must be a valid 2-digit Indian state code (01-38 or 97)"
        )
        String stateCode,

        @NotBlank(message = "PIN code is required")
        @Pattern(
                regexp = "^[1-9][0-9]{5}$",
                message = "PIN code must be a valid 6-digit Indian postal code"
        )
        String zipCode,

        @Size(max = 80, message = "Country must not exceed 80 characters")
        String country,

        Boolean isDefault
) {}

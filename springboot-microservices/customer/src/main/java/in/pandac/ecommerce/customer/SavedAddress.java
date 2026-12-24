package in.pandac.ecommerce.customer;

import lombok.*;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
public class SavedAddress {

    private String id;
    private String label;
    private String recipientName;
    private String phone;
    private String street;
    private String addressLine2;
    private String houseNumber;
    private String city;
    private String state;
    private String stateCode;
    private String zipCode;
    @Builder.Default
    private String country = "India";
    private boolean isDefault;
}

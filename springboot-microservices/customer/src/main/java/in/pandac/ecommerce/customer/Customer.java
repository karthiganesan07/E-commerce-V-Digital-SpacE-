package in.pandac.ecommerce.customer;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Document
public class Customer {

    @Id
    private String id;
    private String firstname;
    private String lastname;
    @Indexed(unique = true)
    private String email;
    private Address address;
    @Builder.Default
    private List<SavedAddress> addresses = new ArrayList<>();
    @JsonIgnore
    private String passwordHash;
    private Role role;
    private Boolean emailVerified;
    private Instant emailVerifiedAt;
    private Instant createdDate;
    private Instant lastModifiedDate;

    public boolean isEffectivelyEmailVerified() {
        return emailVerified == null || emailVerified;
    }
}

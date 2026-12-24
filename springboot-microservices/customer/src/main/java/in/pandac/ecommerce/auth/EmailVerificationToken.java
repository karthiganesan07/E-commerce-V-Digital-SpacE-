package in.pandac.ecommerce.auth;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Document(collection = "email_verification_token")
public class EmailVerificationToken {

    @Id
    private String id;

    @Indexed(unique = true)
    private String tokenHash;

    @Indexed
    private String customerId;

    @Indexed
    private String email;

    @Indexed(expireAfterSeconds = 0)
    private Instant expiresAt;

    private boolean used;

    private Instant usedAt;

    private Instant createdAt;
}

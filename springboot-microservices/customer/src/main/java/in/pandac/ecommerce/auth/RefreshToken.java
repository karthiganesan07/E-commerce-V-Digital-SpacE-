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
@Document(collection = "refresh_token")
public class RefreshToken {

    @Id
    private String id;

    @Indexed(unique = true)
    private String tokenHash;

    @Indexed
    private String familyId;

    @Indexed
    private String customerId;

    @Indexed(expireAfterSeconds = 0)
    private Instant expiresAt;

    private boolean revoked;

    private Instant createdAt;
}

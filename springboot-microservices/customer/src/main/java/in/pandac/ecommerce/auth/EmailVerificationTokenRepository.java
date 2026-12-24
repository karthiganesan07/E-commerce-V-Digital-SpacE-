package in.pandac.ecommerce.auth;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EmailVerificationTokenRepository extends MongoRepository<EmailVerificationToken, String> {

    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    List<EmailVerificationToken> findAllByCustomerIdAndUsedFalse(String customerId);

    Optional<EmailVerificationToken> findFirstByEmailIgnoreCaseOrderByCreatedAtDesc(String email);
}

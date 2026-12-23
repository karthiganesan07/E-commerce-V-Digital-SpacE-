package in.pandac.ecommerce.notification;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;

public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findByRecipientCustomerIdOrderByNotificationDateDesc(String recipientCustomerId);

    List<Notification> findByRecipientCustomerIdAndReadFalseOrderByNotificationDateDesc(String recipientCustomerId);

    long countByRecipientCustomerIdAndReadFalse(String recipientCustomerId);

    boolean existsByDedupeKey(String dedupeKey);

    @Query("{ '$or': [ { 'recipientCustomerId': ?0 }, { 'recipientRole': 'ADMIN' } ] }")
    List<Notification> findAdminVisible(String adminId, Sort sort);

    @Query("{ 'read': false, '$or': [ { 'recipientCustomerId': ?0 }, { 'recipientRole': 'ADMIN' } ] }")
    List<Notification> findAdminVisibleUnread(String adminId, Sort sort);

    @Query(value = "{ 'read': false, '$or': [ { 'recipientCustomerId': ?0 }, { 'recipientRole': 'ADMIN' } ] }", count = true)
    long countAdminVisibleUnread(String adminId);
}

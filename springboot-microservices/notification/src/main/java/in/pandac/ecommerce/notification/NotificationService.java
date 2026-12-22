package in.pandac.ecommerce.notification;

import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.NotificationNotFoundException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;

    public List<NotificationResponse> findForUser(String userId, String role, boolean unreadOnly) {
        requireUserId(userId);
        List<Notification> list;
        if (isAdmin(role)) {
            Sort sort = Sort.by(Sort.Direction.DESC, "notificationDate");
            list = unreadOnly
                    ? repository.findAdminVisibleUnread(userId, sort)
                    : repository.findAdminVisible(userId, sort);
        } else {
            list = unreadOnly
                    ? repository.findByRecipientCustomerIdAndReadFalseOrderByNotificationDateDesc(userId)
                    : repository.findByRecipientCustomerIdOrderByNotificationDateDesc(userId);
        }
        return list.stream().map(NotificationResponse::from).toList();
    }

    public long countUnread(String userId, String role) {
        requireUserId(userId);
        if (isAdmin(role)) {
            return repository.countAdminVisibleUnread(userId);
        }
        return repository.countByRecipientCustomerIdAndReadFalse(userId);
    }

    public NotificationResponse markRead(String notificationId, String userId, String role) {
        requireUserId(userId);
        Notification notif = repository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException("Notification not found with ID: " + notificationId));
        if (!canAccess(notif, userId, role)) {
            throw new ForbiddenException("You do not have permission to modify this notification.");
        }
        if (!notif.isRead()) {
            notif.setRead(true);
            notif.setReadAt(LocalDateTime.now());
            notif = repository.save(notif);
        }
        return NotificationResponse.from(notif);
    }

    public int markAllRead(String userId, String role) {
        requireUserId(userId);
        List<Notification> unread = isAdmin(role)
                ? repository.findAdminVisibleUnread(userId, Sort.by(Sort.Direction.DESC, "notificationDate"))
                : repository.findByRecipientCustomerIdAndReadFalseOrderByNotificationDateDesc(userId);
        if (unread.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        unread.forEach(n -> {
            n.setRead(true);
            n.setReadAt(now);
        });
        repository.saveAll(unread);
        return unread.size();
    }

    private boolean canAccess(Notification n, String userId, String role) {
        if (isAdmin(role)) {
            return "ADMIN".equalsIgnoreCase(n.getRecipientRole()) || userId.equals(n.getRecipientCustomerId());
        }
        return userId.equals(n.getRecipientCustomerId());
    }

    private void requireUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new UnauthorizedException("Authenticated user ID is required.");
        }
    }

    private boolean isAdmin(String role) {
        return "ADMIN".equalsIgnoreCase(role);
    }
}

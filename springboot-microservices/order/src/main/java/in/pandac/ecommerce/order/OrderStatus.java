package in.pandac.ecommerce.order;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PAYMENT_FAILED,
    PROCESSING,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean isCancellable() {
        return this == PENDING || this == CONFIRMED || this == PROCESSING;
    }

    public boolean canAdminTransitionTo(OrderStatus next) {
        if (next == null || next == this) {
            return false;
        }
        return switch (this) {
            case CONFIRMED -> Set.of(PROCESSING, SHIPPED, CANCELLED).contains(next);
            case PROCESSING -> EnumSet.of(SHIPPED, CANCELLED).contains(next);
            case SHIPPED -> next == DELIVERED;
            case PENDING -> Set.of(CONFIRMED, PAYMENT_FAILED, CANCELLED).contains(next);
            case PAYMENT_FAILED, DELIVERED, CANCELLED -> false;
        };
    }
}

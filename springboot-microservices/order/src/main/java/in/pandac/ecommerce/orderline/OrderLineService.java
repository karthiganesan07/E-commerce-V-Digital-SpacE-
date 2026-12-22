package in.pandac.ecommerce.orderline;

import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.exception.UnauthorizedException;
import in.pandac.ecommerce.order.Order;
import in.pandac.ecommerce.order.OrderRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderLineService {

    private final OrderLineRepository repository;
    private final OrderLineMapper mapper;
    private final OrderRepository orderRepository;

    public Integer saveOrderLine(OrderLineRequest request) {
        var order = mapper.toOrderLine(request);
        return repository.save(order).getId();
    }

    public List<OrderLineResponse> findAllByOrderId(Integer orderId, String requesterId, String requesterRole) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException("No order found with the provided ID: " + orderId));
        if (!"ADMIN".equalsIgnoreCase(requesterRole)) {
            if (requesterId == null || requesterId.isBlank()) {
                throw new UnauthorizedException("Authenticated user ID is required.");
            }
            if (!requesterId.equals(order.getCustomerId())) {
                throw new ForbiddenException("You do not have permission to view lines for this order.");
            }
        }
        return repository.findAllByOrderId(orderId)
                .stream()
                .map(mapper::toOrderLineResponse)
                .toList();
    }
}

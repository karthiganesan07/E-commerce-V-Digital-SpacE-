package in.pandac.ecommerce.product;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Getter
@Setter
@Entity
@Table(name = "stock_movement_ledger")
public class StockMovementLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "order_reference", nullable = false)
    private String orderReference;

    @Column(name = "product_id", nullable = false)
    private Integer productId;

    @Column(name = "movement_type", nullable = false, length = 32)
    private String movementType;

    @Column(nullable = false)
    private double quantity;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();
}

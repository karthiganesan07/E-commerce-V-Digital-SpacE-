package in.pandac.ecommerce.product;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementLedgerRepository extends JpaRepository<StockMovementLedger, Integer> {

    boolean existsByOrderReferenceAndProductIdAndMovementType(
            String orderReference,
            Integer productId,
            String movementType
    );
}

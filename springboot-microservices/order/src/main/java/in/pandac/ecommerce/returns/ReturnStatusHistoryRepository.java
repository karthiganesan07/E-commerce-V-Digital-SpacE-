package in.pandac.ecommerce.returns;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReturnStatusHistoryRepository extends JpaRepository<ReturnStatusHistory, Long> {

    List<ReturnStatusHistory> findAllByReturnIdOrderByCreatedAtAscIdAsc(Long returnId);
}

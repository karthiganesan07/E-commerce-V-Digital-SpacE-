package in.pandac.ecommerce.category;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Integer> {
    Optional<Category> findByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, Integer id);
    boolean existsByNameIgnoreCaseAndParentIsNull(String name);
    boolean existsByNameIgnoreCaseAndParentIsNullAndIdNot(String name, Integer id);
    boolean existsByNameIgnoreCaseAndParentId(String name, Integer parentId);
    boolean existsByNameIgnoreCaseAndParentIdAndIdNot(String name, Integer parentId, Integer id);
    boolean existsByParentId(Integer parentId);
    @Query("select c from Category c left join fetch c.parent order by c.name asc")
    List<Category> findAllByOrderByNameAsc();
}

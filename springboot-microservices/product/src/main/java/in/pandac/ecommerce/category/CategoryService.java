package in.pandac.ecommerce.category;

import in.pandac.ecommerce.category.CategoryDtos.CategoryRequest;
import in.pandac.ecommerce.category.CategoryDtos.CategoryResponse;
import in.pandac.ecommerce.exception.ConflictException;
import in.pandac.ecommerce.product.ProductRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll() {
        return findAll(null, null);
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> findAll(Boolean topLevelOnly, Integer parentId) {
        Map<Integer, Long> counts = computeActiveCategoryCounts();
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .filter(c -> !Boolean.TRUE.equals(topLevelOnly) || c.getParent() == null)
                .filter(c -> parentId == null || (c.getParent() != null && parentId.equals(c.getParent().getId())))
                .map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse findById(Integer id) {
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Category not found with ID: " + id));
        long count = productRepository.countActiveInHierarchy(c.getId());
        return toResponse(c, count);
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        Category parent = resolveParent(request.parentId(), null);
        boolean duplicate = parent == null
                ? categoryRepository.existsByNameIgnoreCaseAndParentIsNull(name)
                : categoryRepository.existsByNameIgnoreCaseAndParentId(name, parent.getId());
        if (duplicate) {
            throw new ConflictException("Category already exists: " + name);
        }
        Category saved = categoryRepository.save(Category.builder()
                .name(name)
                .description(request.description() != null ? request.description().trim() : null)
                .parent(parent)
                .build());
        return toResponse(saved, 0L);
    }

    @Transactional
    public CategoryResponse update(Integer id, CategoryRequest request) {
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Category not found with ID: " + id));
        String name = request.name().trim();
        Category parent = request.parentId() != null ? resolveParent(request.parentId(), id) : null;
        boolean duplicate = parent == null
                ? categoryRepository.existsByNameIgnoreCaseAndParentIsNullAndIdNot(name, id)
                : categoryRepository.existsByNameIgnoreCaseAndParentIdAndIdNot(name, parent.getId(), id);
        if (duplicate) {
            throw new ConflictException("Category already exists: " + name);
        }
        c.setName(name);
        if (request.description() != null) {
            c.setDescription(request.description().trim());
        }
        c.setParent(parent);
        Category saved = categoryRepository.save(c);
        long count = productRepository.countActiveInHierarchy(saved.getId());
        return toResponse(saved, count);
    }

    public void delete(Integer id) {
        if (!categoryRepository.existsById(id)) {
            throw new EntityNotFoundException("Category not found with ID: " + id);
        }
        if (categoryRepository.existsByParentId(id)) {
            throw new ConflictException("Cannot delete category while subcategories belong to it.");
        }
        if (productRepository.existsByCategoryIdOrSubcategoryId(id, id)) {
            throw new ConflictException("Cannot delete category while products still belong to it.");
        }
        categoryRepository.deleteById(id);
    }

    private Category resolveParent(Integer parentId, Integer selfId) {
        if (parentId == null) {
            return null;
        }
        if (selfId != null && selfId.equals(parentId)) {
            throw new IllegalArgumentException("Category cannot be its own parent.");
        }
        Category parent = categoryRepository.findById(parentId)
                .orElseThrow(() -> new EntityNotFoundException("Parent category not found with ID: " + parentId));
        Category cursor = parent;
        while (cursor != null) {
            if (selfId != null && selfId.equals(cursor.getId())) {
                throw new IllegalArgumentException("Circular category hierarchy is not allowed.");
            }
            cursor = cursor.getParent();
        }
        return parent;
    }

    private Map<Integer, Long> computeActiveCategoryCounts() {
        Map<Integer, Long> counts = new HashMap<>();
        for (Object[] row : productRepository.countActiveCategoryHierarchy()) {
            if (row[3] instanceof Number n) {
                long cnt = n.longValue();
                Set<Integer> affected = new HashSet<>();
                if (row[0] instanceof Integer catId) affected.add(catId);
                if (row[1] instanceof Integer subId) affected.add(subId);
                if (row[2] instanceof Integer subParentId) affected.add(subParentId);
                for (Integer cid : affected) {
                    counts.merge(cid, cnt, Long::sum);
                }
            }
        }
        return counts;
    }

    private CategoryResponse toResponse(Category c, long count) {
        Category parent = c.getParent();
        return new CategoryResponse(
                c.getId(),
                c.getName(),
                c.getDescription(),
                parent != null ? parent.getId() : null,
                parent != null ? parent.getName() : null,
                count
        );
    }
}

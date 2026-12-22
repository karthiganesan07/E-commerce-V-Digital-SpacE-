package in.pandac.ecommerce.category;

import jakarta.validation.constraints.NotBlank;

public final class CategoryDtos {

    private CategoryDtos() {}

    public record CategoryRequest(
            @NotBlank(message = "Category name is required")
            String name,
            String description,
            Integer parentId
    ) {
        public CategoryRequest(String name, String description) {
            this(name, description, null);
        }
    }

    public record CategoryResponse(
            Integer id,
            String name,
            String description,
            Integer parentId,
            String parentName,
            long productCount
    ) {
        public CategoryResponse(Integer id, String name, String description, long productCount) {
            this(id, name, description, null, null, productCount);
        }
    }
}

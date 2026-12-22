package in.pandac.ecommerce.review;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class ReviewDtos {

    private ReviewDtos() {}

    public record ReviewRequest(
            @Min(value = 1, message = "Rating must be between 1 and 5")
            @Max(value = 5, message = "Rating must be between 1 and 5")
            int rating,
            @Size(max = 200, message = "Title must be at most 200 characters")
            String title,
            @NotBlank(message = "Review comment is required")
            @Size(max = 2000, message = "Comment must be at most 2000 characters")
            String comment,
            String authorName
    ) {}

    public record ReviewModerationRequest(
            @NotNull(message = "Review status is required")
            ReviewStatus status
    ) {}

    public record ReviewResponse(
            Integer id,
            Integer productId,
            String productName,
            String customerId,
            String customerName,
            int rating,
            String title,
            String comment,
            ReviewStatus status,
            boolean verifiedPurchase,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}
}

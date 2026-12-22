package in.pandac.ecommerce.ai;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.util.List;

public final class AiDtos {

    private AiDtos() {}

    public record AiProductSuggestion(
            Integer id,
            String sku,
            String name,
            String brand,
            BigDecimal price,
            BigDecimal discountPrice,
            BigDecimal effectivePrice,
            String categoryName,
            String subcategoryName,
            double availableQuantity,
            String imageUrl,
            double averageRating
    ) {
        public AiProductSuggestion(
                Integer id,
                String sku,
                String name,
                String brand,
                BigDecimal price,
                String categoryName,
                double availableQuantity,
                String imageUrl,
                double averageRating
        ) {
            this(id, sku, name, brand, price, null, price, categoryName, null, availableQuantity, imageUrl, averageRating);
        }
    }

    public record AiSearchRequest(
            @NotBlank(message = "Search query is required")
            String query
    ) {}

    public record AiSearchResponse(
            String query,
            String parsedSummary,
            BigDecimal detectedMaxBudget,
            BigDecimal detectedMinBudget,
            String detectedCategory,
            List<String> keywords,
            String mode,
            List<AiProductSuggestion> products
    ) {}

    public record AiHistoryItem(
            String role,
            String text
    ) {}

    public record AiAssistantRequest(
            @NotBlank(message = "Message is required")
            String message,
            List<AiHistoryItem> history
    ) {}

    public record AiAssistantResponse(
            String content,
            String mode,
            List<AiProductSuggestion> suggestedProducts
    ) {}

    public record AiRecommendationsResponse(
            String strategy,
            String mode,
            List<AiProductSuggestion> products
    ) {}

    public record AiAdminSummaryResponse(
            String summary,
            String mode,
            long activeProducts,
            long lowStockProducts,
            long recentOrdersCount,
            BigDecimal recentRevenue
    ) {}

    public record AiGenerateDescriptionRequest(
            @NotBlank(message = "Product name is required")
            String name,
            String category,
            BigDecimal price,
            String existingDescription,
            List<String> highlights
    ) {}

    public record AiGenerateDescriptionResponse(
            String generatedDescription,
            List<String> bulletHighlights,
            String mode
    ) {}
}

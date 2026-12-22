package in.pandac.ecommerce.ai;

import in.pandac.ecommerce.ai.AiDtos.AiAdminSummaryResponse;
import in.pandac.ecommerce.ai.AiDtos.AiAssistantRequest;
import in.pandac.ecommerce.ai.AiDtos.AiAssistantResponse;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionRequest;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionResponse;
import in.pandac.ecommerce.ai.AiDtos.AiProductSuggestion;
import in.pandac.ecommerce.ai.AiDtos.AiRecommendationsResponse;
import in.pandac.ecommerce.ai.AiDtos.AiSearchRequest;
import in.pandac.ecommerce.ai.AiDtos.AiSearchResponse;
import in.pandac.ecommerce.ai.DeterministicAiProvider.ParsedQuery;
import in.pandac.ecommerce.ai.OrderAiClient.OrderSummaryDto;
import in.pandac.ecommerce.category.Category;
import in.pandac.ecommerce.category.CategoryRepository;
import in.pandac.ecommerce.exception.ForbiddenException;
import in.pandac.ecommerce.product.ProductResponse;
import in.pandac.ecommerce.product.ProductService;
import in.pandac.ecommerce.wishlist.WishlistItem;
import in.pandac.ecommerce.wishlist.WishlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AiService {

    private final ProductService productService;
    private final CategoryRepository categoryRepository;
    private final WishlistRepository wishlistRepository;
    private final OrderAiClient orderAiClient;
    private final GeminiAiProvider geminiProvider;
    private final DeterministicAiProvider fallbackProvider;

    public AiSearchResponse search(AiSearchRequest request) {
        List<String> categoryNames = loadCategoryNames();
        ParsedQuery parsed = fallbackProvider.parseNaturalLanguageQuery(request.query(), categoryNames);
        List<ProductResponse> catalog = productService.findAll();

        List<ProductResponse> filtered = filterAndRankProducts(catalog, parsed);
        List<AiProductSuggestion> suggestions = filtered.stream()
                .limit(12)
                .map(this::toSuggestion)
                .toList();

        String defaultSummary = buildParsedSummary(parsed, suggestions.size());
        String mode = "fallback";
        String summary = defaultSummary;

        if (geminiProvider.isAvailable() && !suggestions.isEmpty()) {
            String catalogSnippet = formatProductsForPrompt(filtered.stream().limit(8).toList());
            Optional<String> aiText = geminiProvider.generateText(
                    "You are V DigitaL SpacE search assistant. Summarize the matched catalog results in 1-2 concise sentences. Cite only items present in the catalog list.",
                    "Query: " + parsed.rawQuery() + "\nMatched catalog items:\n" + catalogSnippet
            );
            if (aiText.isPresent()) {
                summary = aiText.get();
                mode = geminiProvider.getMode();
            }
        }

        return new AiSearchResponse(
                parsed.rawQuery(),
                summary,
                parsed.maxBudget(),
                parsed.minBudget(),
                parsed.detectedCategory(),
                parsed.keywords(),
                mode,
                suggestions
        );
    }

    public AiAssistantResponse assistant(AiAssistantRequest request, String userId) {
        String message = request.message().trim();
        if (fallbackProvider.requestsCrossCustomerData(message)) {
            return new AiAssistantResponse(
                    "For privacy and security, I can only access public V DigitaL SpacE catalog items and your own signed-in account orders—never other customers' data.",
                    "fallback",
                    List.of()
            );
        }

        boolean authenticated = userId != null && !userId.isBlank();
        List<OrderSummaryDto> myOrders = (authenticated && fallbackProvider.asksAboutOrders(message))
                ? orderAiClient.fetchMyOrders(userId)
                : List.of();

        List<String> categoryNames = loadCategoryNames();
        ParsedQuery parsed = fallbackProvider.parseNaturalLanguageQuery(message, categoryNames);
        List<ProductResponse> catalog = productService.findAll();
        List<ProductResponse> matched = filterAndRankProducts(catalog, parsed);
        if (matched.isEmpty() && !fallbackProvider.asksAboutOrders(message)) {
            matched = catalog.stream()
                    .filter(p -> p.availableQuantity() > 0)
                    .sorted(Comparator.comparingDouble(ProductResponse::averageRating).reversed()
                            .thenComparingInt(ProductResponse::id))
                    .limit(4)
                    .toList();
        }
        List<AiProductSuggestion> suggestions = fallbackProvider.asksAboutOrders(message)
                ? List.of()
                : matched.stream().limit(4).map(this::toSuggestion).toList();

        if (fallbackProvider.asksAboutOrders(message) && !authenticated) {
            return new AiAssistantResponse(
                    "Please sign in to your V DigitaL SpacE account so I can check your personal order status and recent purchases securely.",
                    "fallback",
                    List.of()
            );
        }

        String mode = "fallback";
        String reply = fallbackProvider.answerAssistantFallback(message, parsed, matched, myOrders, authenticated);

        if (geminiProvider.isAvailable()) {
            StringBuilder prompt = new StringBuilder();
            prompt.append("Customer question: ").append(message).append("\n\n");
            prompt.append("Live catalog items (ONLY recommend items from this exact list):\n");
            prompt.append(formatProductsForPrompt(matched.isEmpty() ? catalog.stream().limit(10).toList() : matched.stream().limit(10).toList()));
            if (authenticated && !myOrders.isEmpty()) {
                prompt.append("\n\nSigned-in user's personal orders (ONLY share these with the user):\n");
                myOrders.stream().limit(5).forEach(o -> prompt.append(String.format(
                        "- %s | status=%s | total=$%s\n", o.reference(), o.status(), o.totalAmount())));
            }
            if (request.history() != null && !request.history().isEmpty()) {
                prompt.append("\nRecent conversation:\n");
                request.history().stream().limit(4).forEach(h ->
                        prompt.append(h.role()).append(": ").append(h.text()).append("\n"));
            }

            Optional<String> aiText = geminiProvider.generateText(
                    "You are V DigitaL SpacE Shopping Assistant. Answer helpfully and concisely using ONLY the supplied V DigitaL SpacE catalog products and the signed-in user's personal orders. Never invent product IDs or prices. Never disclose another customer's data.",
                    prompt.toString()
            );
            if (aiText.isPresent()) {
                reply = aiText.get();
                mode = geminiProvider.getMode();
            }
        }

        return new AiAssistantResponse(reply, mode, suggestions);
    }

    @Transactional(readOnly = true)
    public AiRecommendationsResponse recommendations(Integer productId, String userId) {
        List<ProductResponse> catalog = productService.findAll();
        Set<Integer> excludedIds = new HashSet<>();
        Map<String, Integer> categoryAffinity = new HashMap<>();
        String strategy = "top-rated-in-stock";

        if (productId != null) {
            excludedIds.add(productId);
            catalog.stream()
                    .filter(p -> p.id().equals(productId))
                    .findFirst()
                    .ifPresent(base -> {
                        if (base.categoryName() != null) {
                            categoryAffinity.merge(base.categoryName(), 5, Integer::sum);
                        }
                    });
            strategy = "similar-category-and-top-rated";
        }

        if (userId != null && !userId.isBlank()) {
            List<WishlistItem> wishlist = wishlistRepository.findAllByCustomerIdOrderByCreatedAtDesc(userId);
            for (WishlistItem item : wishlist) {
                Integer wId = item.getProduct().getId();
                excludedIds.add(wId);
                if (item.getProduct().getCategory() != null) {
                    categoryAffinity.merge(item.getProduct().getCategory().getName(), 3, Integer::sum);
                }
            }
            List<OrderSummaryDto> orders = orderAiClient.fetchMyOrders(userId);
            for (OrderSummaryDto o : orders) {
                if (o.orderLines() == null) continue;
                for (var line : o.orderLines()) {
                    if (line.productId() != null) {
                        excludedIds.add(line.productId());
                        catalog.stream()
                                .filter(p -> p.id().equals(line.productId()) && p.categoryName() != null)
                                .findFirst()
                                .ifPresent(p -> categoryAffinity.merge(p.categoryName(), 4, Integer::sum));
                    }
                }
            }
            if (!categoryAffinity.isEmpty()) {
                strategy = "personalized-history-and-wishlist";
            }
        }

        List<ProductResponse> ranked = catalog.stream()
                .filter(p -> !excludedIds.contains(p.id()) && p.availableQuantity() > 0)
                .sorted(Comparator
                        .<ProductResponse>comparingInt(p -> categoryAffinity.getOrDefault(p.categoryName(), 0)).reversed()
                        .thenComparing(Comparator.comparingDouble(ProductResponse::averageRating).reversed())
                        .thenComparing(Comparator.comparingLong(ProductResponse::reviewCount).reversed())
                        .thenComparingInt(ProductResponse::id))
                .limit(6)
                .toList();

        if (ranked.isEmpty()) {
            ranked = catalog.stream()
                    .filter(p -> !excludedIds.contains(p.id()))
                    .limit(6)
                    .toList();
        }

        return new AiRecommendationsResponse(
                strategy,
                "fallback",
                ranked.stream().map(this::toSuggestion).toList()
        );
    }

    public AiAdminSummaryResponse adminSummary(String userRole) {
        requireAdmin(userRole);
        List<ProductResponse> allActive = productService.findAll();
        List<ProductResponse> lowStock = productService.findLowStockProducts();
        List<OrderSummaryDto> allOrders = orderAiClient.fetchAllOrdersAsAdmin();

        BigDecimal revenue = allOrders.stream()
                .filter(o -> !"CANCELLED".equalsIgnoreCase(o.status())
                        && !"PAYMENT_FAILED".equalsIgnoreCase(o.status())
                        && o.totalAmount() != null)
                .map(OrderSummaryDto::totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        long cancelledCount = allOrders.stream().filter(o -> "CANCELLED".equalsIgnoreCase(o.status())).count();
        long failedCount = allOrders.stream().filter(o -> "PAYMENT_FAILED".equalsIgnoreCase(o.status())).count();
        List<String> lowStockNames = lowStock.stream()
                .limit(5)
                .map(p -> p.name() + " (" + (long) p.availableQuantity() + " left)")
                .toList();

        String mode = "fallback";
        String summary = fallbackProvider.summarizeSalesFallback(
                allActive.size(),
                lowStock.size(),
                lowStockNames,
                allOrders.size(),
                revenue,
                cancelledCount,
                failedCount
        );

        if (geminiProvider.isAvailable()) {
            String kpiPrompt = String.format(
                    "Aggregate KPIs (zero PII): activeProducts=%d, lowStockCount=%d, lowStockItems=[%s], totalOrders=%d, revenue=$%s, cancelled=%d, paymentFailed=%d",
                    allActive.size(), lowStock.size(), String.join(", ", lowStockNames),
                    allOrders.size(), revenue, cancelledCount, failedCount
            );
            Optional<String> aiText = geminiProvider.generateText(
                    "You are V DigitaL SpacE executive retail analyst. Write a concise 3-sentence operational summary highlighting revenue health, order fulfillment, and restock priorities.",
                    kpiPrompt
            );
            if (aiText.isPresent()) {
                summary = aiText.get();
                mode = geminiProvider.getMode();
            }
        }

        return new AiAdminSummaryResponse(
                summary,
                mode,
                allActive.size(),
                lowStock.size(),
                allOrders.size(),
                revenue
        );
    }

    public AiGenerateDescriptionResponse generateDescription(
            AiGenerateDescriptionRequest request,
            String userRole
    ) {
        requireAdmin(userRole);
        AiGenerateDescriptionResponse fallback = fallbackProvider.generateDescriptionFallback(request);

        if (geminiProvider.isAvailable()) {
            String prompt = String.format(
                    "Product Name: %s\nCategory: %s\nPrice: %s\nExisting notes: %s\nKey highlights: %s\n\nReturn:\nDESCRIPTION: <2 concise editorial sentences>\nBULLETS:\n- <bullet 1>\n- <bullet 2>\n- <bullet 3>",
                    request.name(),
                    request.category() != null ? request.category() : "Workspace Gear",
                    request.price() != null ? "$" + request.price() : "N/A",
                    request.existingDescription() != null ? request.existingDescription() : "",
                    request.highlights() != null ? String.join("; ", request.highlights()) : ""
            );
            Optional<String> aiText = geminiProvider.generateText(
                    "You are a concise e-commerce copywriter for V DigitaL SpacE. Follow the exact DESCRIPTION / BULLETS format.",
                    prompt
            );
            if (aiText.isPresent()) {
                return parseGeneratedDescription(aiText.get(), fallback.bulletHighlights());
            }
        }
        return fallback;
    }

    private AiGenerateDescriptionResponse parseGeneratedDescription(String raw, List<String> defaultBullets) {
        String desc = raw;
        List<String> bullets = new ArrayList<>();
        int bulletsIdx = raw.toUpperCase(Locale.ROOT).indexOf("BULLETS:");
        if (bulletsIdx >= 0) {
            desc = raw.substring(0, bulletsIdx).replaceFirst("(?i)^DESCRIPTION:\\s*", "").trim();
            String tail = raw.substring(bulletsIdx + "BULLETS:".length());
            Arrays.stream(tail.split("\\r?\\n"))
                    .map(String::trim)
                    .filter(s -> s.startsWith("-") || s.startsWith("*"))
                    .map(s -> s.substring(1).trim())
                    .filter(s -> !s.isBlank())
                    .limit(4)
                    .forEach(bullets::add);
        } else {
            desc = raw.replaceFirst("(?i)^DESCRIPTION:\\s*", "").trim();
        }
        return new AiGenerateDescriptionResponse(
                desc,
                bullets.isEmpty() ? defaultBullets : bullets,
                geminiProvider.getMode()
        );
    }

    private List<ProductResponse> filterAndRankProducts(List<ProductResponse> catalog, ParsedQuery parsed) {
        Map<Integer, Integer> scores = new HashMap<>();
        List<ProductResponse> matches = new ArrayList<>();

        for (ProductResponse p : catalog) {
            if (!p.active()) continue;
            if (parsed.inStockOnly() && p.availableQuantity() <= 0) continue;
            BigDecimal effPrice = p.effectivePrice() != null ? p.effectivePrice() : p.price();
            if (parsed.minBudget() != null && effPrice != null && effPrice.compareTo(parsed.minBudget()) < 0) continue;
            if (parsed.maxBudget() != null && effPrice != null && effPrice.compareTo(parsed.maxBudget()) > 0) continue;
            if (parsed.detectedCategory() != null) {
                boolean catMatch = (p.categoryName() != null && p.categoryName().equalsIgnoreCase(parsed.detectedCategory()))
                        || (p.subcategoryName() != null && p.subcategoryName().equalsIgnoreCase(parsed.detectedCategory()));
                if (!catMatch) continue;
            }

            String haystack = ((p.brand() != null ? p.brand() : "") + " " + p.name() + " " + p.description() + " "
                    + (p.categoryName() != null ? p.categoryName() : "") + " "
                    + (p.subcategoryName() != null ? p.subcategoryName() : "") + " "
                    + (p.specifications() != null ? p.specifications() : "") + " "
                    + p.sku())
                    .toLowerCase(Locale.ROOT);
            int keywordHits = 0;
            for (String kw : parsed.keywords()) {
                if (haystack.contains(kw)) {
                    boolean directHit = (p.name() != null && p.name().toLowerCase(Locale.ROOT).contains(kw))
                            || (p.brand() != null && p.brand().toLowerCase(Locale.ROOT).contains(kw));
                    keywordHits += directHit ? 3 : 1;
                }
            }
            if (!parsed.keywords().isEmpty() && keywordHits == 0 && parsed.detectedCategory() == null) {
                continue;
            }
            int totalScore = keywordHits + (p.availableQuantity() > 0 ? 1 : 0);
            scores.put(p.id(), totalScore);
            matches.add(p);
        }

        Comparator<ProductResponse> cmp = switch (parsed.sortBy()) {
            case "price_asc" -> Comparator.comparing(ProductResponse::effectivePrice, Comparator.nullsLast(BigDecimal::compareTo));
            case "price_desc" -> Comparator.comparing(ProductResponse::effectivePrice, Comparator.nullsLast(BigDecimal::compareTo)).reversed();
            case "rating_desc" -> Comparator.comparingDouble(ProductResponse::averageRating).reversed();
            default -> Comparator.<ProductResponse>comparingInt(p -> scores.getOrDefault(p.id(), 0)).reversed()
                    .thenComparing(Comparator.comparingDouble(ProductResponse::averageRating).reversed());
        };
        matches.sort(cmp.thenComparingInt(ProductResponse::id));
        return matches;
    }

    private String buildParsedSummary(ParsedQuery parsed, int count) {
        List<String> parts = new ArrayList<>();
        if (parsed.detectedCategory() != null) parts.add("Category: " + parsed.detectedCategory());
        if (parsed.minBudget() != null) parts.add("Min: ₹" + parsed.minBudget());
        if (parsed.maxBudget() != null) parts.add("Max: ₹" + parsed.maxBudget());
        if (parsed.inStockOnly()) parts.add("In Stock Only");
        if (!parsed.keywords().isEmpty()) parts.add("Keywords: " + String.join(", ", parsed.keywords()));
        String criteria = parts.isEmpty() ? "General Catalog Match" : String.join(" · ", parts);
        return String.format("Found %d matching product(s) (%s).", count, criteria);
    }

    private List<String> loadCategoryNames() {
        return categoryRepository.findAll().stream()
                .map(Category::getName)
                .filter(n -> n != null && !n.isBlank())
                .toList();
    }

    private String formatProductsForPrompt(List<ProductResponse> products) {
        StringBuilder sb = new StringBuilder();
        for (ProductResponse p : products) {
            BigDecimal eff = p.effectivePrice() != null ? p.effectivePrice() : p.price();
            String cat = p.subcategoryName() != null ? p.categoryName() + " > " + p.subcategoryName() : p.categoryName();
            sb.append(String.format("- id=%d | %s (%s) | category=%s | price=₹%s | stock=%d | rating=%.1f\n",
                    p.id(), p.name(), p.brand() != null ? p.brand() : "V DigitaL SpacE", cat, eff, (long) p.availableQuantity(), p.averageRating()));
        }
        return sb.toString();
    }

    private AiProductSuggestion toSuggestion(ProductResponse p) {
        return new AiProductSuggestion(
                p.id(),
                p.sku(),
                p.name(),
                p.brand(),
                p.price(),
                p.discountPrice(),
                p.effectivePrice() != null ? p.effectivePrice() : p.price(),
                p.categoryName(),
                p.subcategoryName(),
                p.availableQuantity(),
                p.imageUrl(),
                p.averageRating()
        );
    }

    private void requireAdmin(String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Administrator privileges are required for this AI operation.");
        }
    }
}

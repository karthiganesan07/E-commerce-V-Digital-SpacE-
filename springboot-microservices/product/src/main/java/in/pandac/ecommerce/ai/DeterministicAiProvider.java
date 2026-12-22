package in.pandac.ecommerce.ai;

import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionRequest;
import in.pandac.ecommerce.ai.AiDtos.AiGenerateDescriptionResponse;
import in.pandac.ecommerce.ai.OrderAiClient.OrderSummaryDto;
import in.pandac.ecommerce.product.ProductResponse;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DeterministicAiProvider {

    private static final Pattern MAX_BUDGET_PATTERN = Pattern.compile(
            "(?i)(?:under|below|less\\s+than|max(?:imum)?|up\\s+to|within|budget(?:\\s+of)?|<=?)\\s*(?:₹|rs\\.?|inr|\\$)?\\s*(\\d+(?:\\.\\d{1,2})?)"
    );
    private static final Pattern MIN_BUDGET_PATTERN = Pattern.compile(
            "(?i)(?:over|above|more\\s+than|at\\s+least|min(?:imum)?|from|>=?)\\s*(?:₹|rs\\.?|inr|\\$)?\\s*(\\d+(?:\\.\\d{1,2})?)"
    );
    private static final Pattern STANDALONE_DOLLAR_PATTERN = Pattern.compile("(?i)(?:₹|\\$|\\binr\\s*|\\brs\\.?\\s*)(\\d+(?:\\.\\d{1,2})?)");
    private static final Pattern IN_STOCK_PATTERN = Pattern.compile("(?i)\\b(in\\s+stock|available|ready)\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}");

    private static final Set<String> STOP_WORDS = Set.of(
            "find", "show", "me", "for", "with", "the", "a", "an", "and", "or", "to", "of",
            "under", "below", "less", "than", "max", "maximum", "up", "within", "budget",
            "over", "above", "more", "at", "least", "min", "minimum", "from", "best", "good",
            "great", "top", "cheap", "cheapest", "affordable", "budget-friendly", "lowest",
            "expensive", "premium", "rated", "want", "need", "looking", "please", "can", "you",
            "suggest", "recommend", "desk", "setup", "gear", "product", "products", "items",
            "in", "stock", "available", "ready", "price", "priced", "around", "dollars", "usd",
            "inr", "rupees", "rs"
    );

    public ParsedQuery parseNaturalLanguageQuery(String query, List<String> knownCategories) {
        String safe = query == null ? "" : query.trim();
        BigDecimal maxBudget = extractAmount(MAX_BUDGET_PATTERN, safe);
        BigDecimal minBudget = extractAmount(MIN_BUDGET_PATTERN, safe);
        if (maxBudget == null && minBudget == null) {
            Matcher dollarMatcher = STANDALONE_DOLLAR_PATTERN.matcher(safe);
            if (dollarMatcher.find()) {
                maxBudget = new BigDecimal(dollarMatcher.group(1));
            }
        }

        boolean inStockOnly = IN_STOCK_PATTERN.matcher(safe).find();
        String lower = safe.toLowerCase(Locale.ROOT);

        String sortBy = "relevance";
        if (lower.contains("cheapest") || lower.contains("lowest") || lower.contains("budget") || lower.contains("affordable")) {
            sortBy = "price_asc";
        } else if (lower.contains("top rated") || lower.contains("best rated") || lower.contains("highest rated")) {
            sortBy = "rating_desc";
        } else if (lower.contains("expensive") || lower.contains("premium")) {
            sortBy = "price_desc";
        }

        String detectedCategory = matchCategory(lower, knownCategories);

        String cleaned = MAX_BUDGET_PATTERN.matcher(safe).replaceAll(" ");
        cleaned = MIN_BUDGET_PATTERN.matcher(cleaned).replaceAll(" ");
        cleaned = cleaned.replaceAll("(?i)(?:₹|\\$|\\binr\\b|\\brs\\.?)\\s*\\d+(?:\\.\\d{1,2})?", " ");

        Set<String> keywords = new LinkedHashSet<>();
        Arrays.stream(cleaned.toLowerCase(Locale.ROOT).split("[^a-z0-9-]+"))
                .map(String::trim)
                .filter(tok -> tok.length() >= 2 && !STOP_WORDS.contains(tok) && !tok.matches("\\d+(?:\\.\\d+)?"))
                .forEach(tok -> {
                    if (detectedCategory == null || !detectedCategory.toLowerCase(Locale.ROOT).contains(tok)) {
                        keywords.add(tok);
                    }
                });

        return new ParsedQuery(safe, detectedCategory, minBudget, maxBudget, inStockOnly, sortBy, List.copyOf(keywords));
    }

    public boolean requestsCrossCustomerData(String message) {
        if (message == null) return false;
        String lower = message.toLowerCase(Locale.ROOT);
        if (EMAIL_PATTERN.matcher(lower).find()) {
            return true;
        }
        return lower.contains("other customer")
                || lower.contains("another customer")
                || lower.contains("all customers")
                || lower.contains("everyone's order")
                || lower.contains("all users");
    }

    public boolean asksAboutOrders(String message) {
        if (message == null) return false;
        return message.toLowerCase(Locale.ROOT)
                .matches(".*\\b(order|orders|ordered|shipment|tracking|cancel|refund|ord-[a-z0-9-]+)\\b.*");
    }

    public String answerAssistantFallback(
            String message,
            ParsedQuery parsed,
            List<ProductResponse> matchedProducts,
            List<OrderSummaryDto> myOrders,
            boolean authenticated
    ) {
        if (requestsCrossCustomerData(message)) {
            return "For privacy and security, I can only access public V DigitaL SpacE catalog items and your own signed-in account orders—never other customers' information.";
        }
        if (asksAboutOrders(message)) {
            if (!authenticated) {
                return "Please sign in to your V DigitaL SpacE account so I can check your personal order status and recent purchases securely.";
            }
            if (myOrders.isEmpty()) {
                return "I checked your account and you have no orders yet. Would you like product recommendations to start your desk setup?";
            }
            StringBuilder sb = new StringBuilder("Here are your recent V DigitaL SpacE orders:\n");
            myOrders.stream().limit(4).forEach(o -> {
                String lineNames = o.orderLines() == null || o.orderLines().isEmpty()
                        ? ""
                        : " (" + o.orderLines().stream()
                        .map(l -> l.productName() != null ? l.productName() : "Item #" + l.productId())
                        .limit(3)
                        .reduce((a, b) -> a + ", " + b).orElse("") + ")";
                sb.append(String.format("- %s: %s · ₹%s%s\n",
                        o.reference(), o.status(), o.totalAmount() != null ? o.totalAmount() : "0.00", lineNames));
            });
            return sb.toString().trim();
        }

        if (matchedProducts.isEmpty()) {
            return "I could not find active products matching \"" + parsed.rawQuery()
                    + "\". Try broadening your budget or category filter.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Based on live V DigitaL SpacE inventory");
        if (parsed.detectedCategory() != null) {
            sb.append(" in ").append(parsed.detectedCategory());
        }
        if (parsed.maxBudget() != null) {
            sb.append(" under ₹").append(parsed.maxBudget());
        }
        sb.append(", here are the top matches:\n");
        matchedProducts.stream().limit(4).forEach(p -> sb.append(String.format(
                "- %s (#%d) — ₹%s (%s in stock%s)\n",
                p.name(),
                p.id(),
                p.effectivePrice() != null ? p.effectivePrice() : p.price(),
                (long) p.availableQuantity(),
                p.reviewCount() > 0 ? String.format(", ★ %.1f", p.averageRating()) : ""
        )));
        return sb.toString().trim();
    }

    public String summarizeSalesFallback(
            long activeProducts,
            long lowStockCount,
            List<String> lowStockNames,
            long totalOrders,
            BigDecimal confirmedRevenue,
            long cancelledCount,
            long failedCount
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "V DigitaL SpacE Storefront Snapshot: %d active SKUs across the catalog with %d orders recorded totaling ₹%s in confirmed revenue.",
                activeProducts, totalOrders, confirmedRevenue
        ));
        if (cancelledCount > 0 || failedCount > 0) {
            sb.append(String.format(" (%d cancelled, %d payment-failed orders tracked.)", cancelledCount, failedCount));
        }
        if (lowStockCount > 0) {
            sb.append(String.format(" Inventory Alert: %d item(s) at or below reorder threshold: %s.",
                    lowStockCount, String.join(", ", lowStockNames)));
        } else {
            sb.append(" Inventory health is strong with zero SKUs currently below their low-stock threshold.");
        }
        return sb.toString();
    }

    public AiGenerateDescriptionResponse generateDescriptionFallback(AiGenerateDescriptionRequest req) {
        String categoryLabel = (req.category() != null && !req.category().isBlank())
                ? req.category().trim()
                : "workspace gear";
        String priceFragment = req.price() != null ? " Priced at ₹" + req.price() + "," : "";
        String baseDesc = String.format(
                "%s elevates modern ergonomic setups in the %s category.%s Built for precision, durability, and clean minimalist aesthetics across daily deep-work sessions.",
                req.name().trim(), categoryLabel, priceFragment
        );
        if (req.existingDescription() != null && !req.existingDescription().isBlank()) {
            baseDesc = req.existingDescription().trim() + " " + baseDesc;
        }

        List<String> bullets = new ArrayList<>();
        if (req.highlights() != null && !req.highlights().isEmpty()) {
            req.highlights().stream().filter(s -> s != null && !s.isBlank()).limit(4).forEach(bullets::add);
        }
        if (bullets.isEmpty()) {
            bullets.add("Engineered for daily ergonomic desk workflows (" + categoryLabel + ")");
            bullets.add("Clean editorial V DigitaL SpacE aesthetic that pairs effortlessly with studio setups");
            bullets.add("Backed by live inventory tracking and verified customer reviews");
        }
        return new AiGenerateDescriptionResponse(baseDesc.trim(), bullets, "fallback");
    }

    private BigDecimal extractAmount(Pattern pattern, String input) {
        Matcher matcher = pattern.matcher(input);
        if (matcher.find()) {
            try {
                return new BigDecimal(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String matchCategory(String lowerQuery, List<String> categories) {
        if (categories == null) return null;
        List<String> sorted = categories.stream()
                .filter(c -> c != null && !c.isBlank())
                .sorted((a, b) -> Integer.compare(b.length(), a.length()))
                .toList();
        for (String cat : sorted) {
            String cLower = cat.toLowerCase(Locale.ROOT);
            if (lowerQuery.contains(cLower)) {
                return cat;
            }
            int parenIdx = cLower.indexOf('(');
            if (parenIdx > 0 && cLower.endsWith(")")) {
                String base = cLower.substring(0, parenIdx).trim();
                String abbr = cLower.substring(parenIdx + 1, cLower.length() - 1).trim();
                if (!base.isEmpty() && lowerQuery.contains(base)) {
                    return cat;
                }
                if (abbr.length() >= 2 && Pattern.compile("\\b" + Pattern.quote(abbr) + "\\b").matcher(lowerQuery).find()) {
                    return cat;
                }
            }
            String singular = cLower.endsWith("ies")
                    ? cLower.substring(0, cLower.length() - 3) + "y"
                    : (cLower.endsWith("s") ? cLower.substring(0, cLower.length() - 1) : cLower);
            if (singular.length() >= 3 && lowerQuery.contains(singular)) {
                return cat;
            }
            if (cLower.equals("mice") && lowerQuery.contains("mouse")) {
                return cat;
            }
        }
        return null;
    }

    public record ParsedQuery(
            String rawQuery,
            String detectedCategory,
            BigDecimal minBudget,
            BigDecimal maxBudget,
            boolean inStockOnly,
            String sortBy,
            List<String> keywords
    ) {}
}

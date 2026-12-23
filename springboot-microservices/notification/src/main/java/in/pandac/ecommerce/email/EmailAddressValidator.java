package in.pandac.ecommerce.email;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates sender and recipient email addresses before SMTP delivery.
 * Blocks malformed addresses and reserved/test domains (such as .test, .local,
 * .invalid, .localhost, and example.*) from ever reaching external SMTP relays
 * like Gmail (preventing DNS NXDOMAIN bounces), while still permitting safe
 * capture in local-only dev sinks (MailDev / Mailpit on localhost).
 */
public final class EmailAddressValidator {

    private static final Pattern STRICT_EMAIL = Pattern.compile(
            "^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$"
    );

    private static final Set<String> RESERVED_TLDS = Set.of(
            "test", "local", "localhost", "invalid", "internal", "arpa", "example", "home", "lan",
            "placeholder", "dummy"
    );

    private static final Set<String> RESERVED_DOMAINS = Set.of(
            "example.com", "example.org", "example.net",
            "placeholder.com", "placeholder.org", "placeholder.net",
            "domain.com", "yourdomain.com", "test.com", "dummy.com", "invalid.com"
    );

    private static final Set<String> PLACEHOLDER_LOCAL_PARTS = Set.of(
            "placeholder", "dummy", "nobody", "invalid", "noreply", "no-reply", "donotreply", "do-not-reply"
    );

    private static final Set<String> LOCAL_TRAP_HOSTS = Set.of(
            "localhost", "127.0.0.1", "::1", "[::1]", "0.0.0.0", "mail-dev", "maildev", "mailpit"
    );

    private static final String DEFAULT_LOCAL_FROM = "no-reply@localhost";

    private EmailAddressValidator() {}

    public static boolean hasValidSyntax(String rawEmail) {
        if (rawEmail == null) {
            return false;
        }
        String trimmed = rawEmail.trim();
        if (trimmed.isEmpty() || trimmed.length() > 254) {
            return false;
        }
        if (trimmed.indexOf('\r') >= 0 || trimmed.indexOf('\n') >= 0) {
            return false;
        }
        if (trimmed.contains("..")) {
            return false;
        }
        return STRICT_EMAIL.matcher(trimmed).matches();
    }

    public static String extractDomain(String email) {
        if (email == null) {
            return "";
        }
        int at = email.lastIndexOf('@');
        if (at < 0 || at == email.length() - 1) {
            return "";
        }
        return email.substring(at + 1).trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isNonRoutableOrTestDomain(String email) {
        String domain = extractDomain(email);
        if (domain.isEmpty()) {
            return true;
        }
        if (RESERVED_DOMAINS.contains(domain)) {
            return true;
        }
        for (String reserved : RESERVED_DOMAINS) {
            if (domain.endsWith("." + reserved)) {
                return true;
            }
        }
        int lastDot = domain.lastIndexOf('.');
        String tld = lastDot >= 0 ? domain.substring(lastDot + 1) : domain;
        return RESERVED_TLDS.contains(tld);
    }

    public static boolean isLocalTrapHost(String smtpHost) {
        if (smtpHost == null || smtpHost.isBlank()) {
            return false;
        }
        String normalized = smtpHost.trim().toLowerCase(Locale.ROOT);
        return LOCAL_TRAP_HOSTS.contains(normalized) || normalized.endsWith(".local");
    }

    public static boolean isPlaceholderAddress(String email) {
        if (isNonRoutableOrTestDomain(email)) {
            return true;
        }
        int at = email != null ? email.lastIndexOf('@') : -1;
        if (at <= 0) {
            return true;
        }
        String local = email.substring(0, at).trim().toLowerCase(Locale.ROOT);
        int plus = local.indexOf('+');
        String baseLocal = plus > 0 ? local.substring(0, plus) : local;
        return PLACEHOLDER_LOCAL_PARTS.contains(baseLocal);
    }

    public static DeliveryValidationResult validateForDelivery(
            String recipientEmail,
            String smtpHost,
            String configuredFrom,
            boolean smtpAuthEnabled,
            String smtpUsername,
            String smtpPassword,
            boolean allowLocalTestDomains
    ) {
        if (smtpHost == null || smtpHost.isBlank()) {
            return DeliveryValidationResult.rejected("SMTP host (MAIL_HOST) is not configured.");
        }
        if (recipientEmail == null || recipientEmail.isBlank()) {
            return DeliveryValidationResult.rejected("Recipient email address is blank.");
        }
        String normalizedRecipient = recipientEmail.trim();
        if (!hasValidSyntax(normalizedRecipient)) {
            return DeliveryValidationResult.rejected("Recipient email has invalid syntax.");
        }

        boolean localSink = isLocalTrapHost(smtpHost);
        boolean nonRoutableRecipient = isPlaceholderAddress(normalizedRecipient);

        if (localSink) {
            if (nonRoutableRecipient && !allowLocalTestDomains) {
                return DeliveryValidationResult.rejected(
                        "Non-routable or placeholder address blocked by policy."
                );
            }
            String trimmedFrom = configuredFrom != null ? configuredFrom.trim() : "";
            String effectiveFrom = (!trimmedFrom.isEmpty() && isLocallySafeFrom(trimmedFrom))
                    ? trimmedFrom
                    : DEFAULT_LOCAL_FROM;
            return DeliveryValidationResult.ok(normalizedRecipient, effectiveFrom, true);
        }

        // External SMTP mode (e.g., Gmail or production relay): enforce strict public routability & credentials
        if (nonRoutableRecipient) {
            return DeliveryValidationResult.rejected(
                    "Blocked external SMTP delivery to non-routable/placeholder recipient '@"
                            + extractDomain(normalizedRecipient) + "'."
            );
        }

        String trimmedFrom = configuredFrom != null ? configuredFrom.trim() : "";
        if (trimmedFrom.isEmpty() || !hasValidSyntax(trimmedFrom) || isNonRoutableOrTestDomain(trimmedFrom)) {
            return DeliveryValidationResult.rejected(
                    "External SMTP sender address (MAIL_FROM) is missing or uses a non-routable domain."
            );
        }

        if (smtpAuthEnabled && (isBlank(smtpUsername) || isBlank(smtpPassword))) {
            return DeliveryValidationResult.rejected(
                    "SMTP authentication is enabled but MAIL_USERNAME/MAIL_PASSWORD is missing."
            );
        }

        return DeliveryValidationResult.ok(normalizedRecipient, trimmedFrom, false);
    }

    public static String maskForLog(String email) {
        if (email == null || email.isBlank()) {
            return "<empty>";
        }
        String singleLine = email.replaceAll("[\\r\\n\\t]+", "_");
        int at = singleLine.indexOf('@');
        if (at <= 0) {
            return "<invalid>";
        }
        String domain = singleLine.substring(at + 1).trim();
        return "***@" + domain;
    }

    private static boolean isLocallySafeFrom(String candidate) {
        return candidate.indexOf('\r') < 0
                && candidate.indexOf('\n') < 0
                && candidate.contains("@")
                && candidate.length() <= 254;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public record DeliveryValidationResult(
            boolean allowed,
            String normalizedRecipient,
            String effectiveFrom,
            boolean localSink,
            String rejectReason
    ) {
        static DeliveryValidationResult ok(String recipient, String from, boolean localSink) {
            return new DeliveryValidationResult(true, recipient, from, localSink, null);
        }

        static DeliveryValidationResult rejected(String reason) {
            return new DeliveryValidationResult(false, null, null, false, reason);
        }
    }
}

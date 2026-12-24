package in.pandac.ecommerce.auth;

import java.util.regex.Pattern;

public final class PasswordPolicy {

    private static final int MIN_LEN = 8;
    private static final int MAX_LEN = 100;
    private static final Pattern UPPER = Pattern.compile("[A-Z]");
    private static final Pattern LOWER = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    private PasswordPolicy() {}

    public static String validateMessage(String password) {
        if (password == null || password.length() < MIN_LEN || password.length() > MAX_LEN) {
            return "Password must be between 8 and 100 characters.";
        }
        if (!UPPER.matcher(password).find() || !LOWER.matcher(password).find() || !DIGIT.matcher(password).find()) {
            return "Password must include uppercase letters, lowercase letters, and at least one number.";
        }
        return null;
    }

    public static boolean isStrong(String password) {
        return validateMessage(password) == null;
    }
}

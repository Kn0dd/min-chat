package org.example.min.common.validation;

public final class PasswordPolicy {
    private static final int MIN_LENGTH = 8;

    private PasswordPolicy() {
    }

    public static String validationError(String password) {
        if (password == null || password.isBlank()) {
            return "Password must not be empty";
        }
        if (password.codePointCount(0, password.length()) < MIN_LENGTH) {
            return "Password must contain at least 8 characters";
        }

        boolean hasUppercase = false;
        boolean hasLowercase = false;
        for (int offset = 0; offset < password.length();) {
            int codePoint = password.codePointAt(offset);
            hasUppercase |= Character.isUpperCase(codePoint);
            hasLowercase |= Character.isLowerCase(codePoint);
            offset += Character.charCount(codePoint);
        }
        if (!hasUppercase) {
            return "Password must contain at least one uppercase letter";
        }
        if (!hasLowercase) {
            return "Password must contain at least one lowercase letter";
        }
        return null;
    }
}
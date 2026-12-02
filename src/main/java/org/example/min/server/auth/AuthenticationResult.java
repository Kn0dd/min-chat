package org.example.min.server.auth;

public record AuthenticationResult(String username, String message) {
    public static AuthenticationResult success(String username, String message) {
        return new AuthenticationResult(username, message);
    }
}
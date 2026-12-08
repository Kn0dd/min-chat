package org.example.min.server.auth;

public record AuthenticationResult(String login, String nickname, String message) {
    public static AuthenticationResult success(String login, String nickname, String message) {
        return new AuthenticationResult(login, nickname, message);
    }
}

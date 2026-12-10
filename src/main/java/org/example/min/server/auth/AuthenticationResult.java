package org.example.min.server.auth;

public record AuthenticationResult(String login, String nickname, String avatar, String message) {
    public static AuthenticationResult success(String login, String nickname, String avatar, String message) {
        return new AuthenticationResult(login, nickname, avatar, message);
    }
}

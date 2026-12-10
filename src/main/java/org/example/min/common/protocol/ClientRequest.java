package org.example.min.common.protocol;

public record ClientRequest(
        MessageType type,
        String username,
        String password,
        String content,
        String nickname,
        String avatar
) {
}

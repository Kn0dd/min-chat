package org.example.min.common.protocol;

public record ServerResponse(
        MessageType type,
        boolean success,
        String username,
        String content,
        Integer userCount,
        ErrorCode errorCode
) {
    public static ServerResponse pong() {
        return new ServerResponse(MessageType.PONG, true, null, "pong", null, null);
    }

    public static ServerResponse error(ErrorCode errorCode, String content) {
        return new ServerResponse(MessageType.ERROR, false, null, content, null, errorCode);
    }

    public static ServerResponse userCount(int userCount) {
        return new ServerResponse(MessageType.USER_COUNT, true, null, null, userCount, null);
    }

    public static ServerResponse userList(String nicknames) {
        return new ServerResponse(MessageType.USER_LIST, true, null, nicknames, null, null);
    }

    public static ServerResponse chatMessage(String username, String content) {
        return new ServerResponse(MessageType.CHAT_MESSAGE, true, username, content, null, null);
    }
}
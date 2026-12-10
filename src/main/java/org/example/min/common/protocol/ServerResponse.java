package org.example.min.common.protocol;

public record ServerResponse(
        MessageType type,
        boolean success,
        String username,
        String content,
        Integer userCount,
        ErrorCode errorCode,
        String avatar,
        boolean administrator
) {
    public ServerResponse(MessageType type, boolean success, String username, String content, Integer userCount,
                          ErrorCode errorCode, String avatar) {
        this(type, success, username, content, userCount, errorCode, avatar, false);
    }

    public static ServerResponse pong() {
        return new ServerResponse(MessageType.PONG, true, null, "pong", null, null, null);
    }

    public static ServerResponse error(ErrorCode errorCode, String content) {
        return new ServerResponse(MessageType.ERROR, false, null, content, null, errorCode, null);
    }

    public static ServerResponse userCount(int userCount) {
        return new ServerResponse(MessageType.USER_COUNT, true, null, null, userCount, null, null);
    }

    public static ServerResponse userList(String nicknames) {
        return new ServerResponse(MessageType.USER_LIST, true, null, nicknames, null, null, null);
    }

    public static ServerResponse accountUpdated(String previousNickname, String nickname, String avatar) {
        return new ServerResponse(MessageType.ACCOUNT_UPDATED, true, nickname, previousNickname, null, null, avatar);
    }

    public static ServerResponse passwordChanged() {
        return new ServerResponse(MessageType.PASSWORD_CHANGED, true, null, "Password changed", null, null, null);
    }

    public static ServerResponse logoutResult() {
        return new ServerResponse(MessageType.LOGOUT_RESULT, true, null, "Signed out", null, null, null);
    }

    public static ServerResponse chatMessage(String username, String content, String avatar) {
        return new ServerResponse(MessageType.CHAT_MESSAGE, true, username, content, null, null, avatar);
    }
}
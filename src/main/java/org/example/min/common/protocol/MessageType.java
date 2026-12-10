package org.example.min.common.protocol;

public enum MessageType {
    PING,
    PONG,
    REGISTER,
    LOGIN,
    AUTH_RESULT,
    CHAT_SEND,
    CHAT_MESSAGE,
    USER_COUNT,
    LIST_USERS,
    USER_LIST,
    KICK,
    UPDATE_ACCOUNT,
    ACCOUNT_UPDATED,
    CHANGE_PASSWORD,
    PASSWORD_CHANGED,
    LOGOUT,
    LOGOUT_RESULT,
    ERROR
}
package org.example.min.server.exception;

import org.example.min.common.protocol.ErrorCode;

public final class AuthenticationException extends Exception {
    private final ErrorCode errorCode;

    public AuthenticationException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
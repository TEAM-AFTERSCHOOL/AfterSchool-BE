package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.exception.ErrorCode;
import lombok.Getter;

@Getter
public class JwtAuthenticationException extends RuntimeException {

    private final ErrorCode errorCode;

    public JwtAuthenticationException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
    }

    public JwtAuthenticationException(ErrorCode errorCode) {
        this(errorCode, null);
    }
}

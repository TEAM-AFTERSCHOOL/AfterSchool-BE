package com.teamafterschool.afterschool.global.exception;

import java.util.Objects;
import lombok.Getter;

/**
 * 비즈니스 규칙 위반을 나타내는 공통 예외.
 * 상황은 예외 클래스가 아니라 {@link ErrorCode}로 구분한다.
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "errorCode must not be null").getMessage());
        this.errorCode = errorCode;
    }
}

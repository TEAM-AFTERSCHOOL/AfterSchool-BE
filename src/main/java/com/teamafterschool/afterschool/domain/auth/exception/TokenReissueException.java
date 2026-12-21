package com.teamafterschool.afterschool.domain.auth.exception;

import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;

/**
 * 재발급할 수 없어 다시 로그인해야 하는 경우. (D-004: 다르게 처리해야 하는 예외)
 * 다른 BusinessException과 달리 응답에서 토큰 쿠키를 삭제해야 하므로 GlobalExceptionHandler가 따로 처리한다.
 * HttpOnly 쿠키라 프론트가 직접 지울 수 없기 때문이다.
 */
public class TokenReissueException extends BusinessException {

    public TokenReissueException(ErrorCode errorCode) {
        super(errorCode);
    }
}

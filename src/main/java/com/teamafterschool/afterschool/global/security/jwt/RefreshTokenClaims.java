package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.security.AuthUser;

/**
 * 검증된 리프레시 토큰의 내용.
 * sessionId(sid)는 로그인할 때 정해져 재발급해도 바뀌지 않으므로, 재발급한 토큰이 같은 세션을 이어받게 한다.
 */
public record RefreshTokenClaims(AuthUser authUser, String sessionId) {
}

package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.security.AuthUser;

/**
 * 검증된 액세스 토큰의 내용.
 * sessionId(sid)는 로그인할 때 정해져 재발급해도 바뀌지 않는다. 로그아웃은 이 값으로 세션을 끝내고 블랙리스트에 올려,
 * 같은 세션에서 재발급된 토큰까지 함께 막는다.
 */
public record AccessTokenClaims(AuthUser authUser, String sessionId) {
}

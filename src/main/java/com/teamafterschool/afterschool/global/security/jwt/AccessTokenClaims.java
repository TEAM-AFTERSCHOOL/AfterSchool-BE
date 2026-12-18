package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.security.AuthUser;
import java.time.Instant;

/**
 * 검증된 액세스 토큰의 내용.
 * tokenId(jti)는 로그아웃한 토큰 하나만 블랙리스트로 막기 위한 식별자이고, expiresAt은 블랙리스트 보관 기간을 정한다.
 */
public record AccessTokenClaims(AuthUser authUser, String tokenId, Instant expiresAt) {
}

package com.teamafterschool.afterschool.domain.auth.dto;

/**
 * 로그인 서비스의 결과. 토큰은 컨트롤러에서 쿠키로 내려주고, 응답 바디에는 LoginResponse만 담는다.
 */
public record LoginResult(
        Long id,
        String accessToken,
        String refreshToken,
        boolean initialSetupRequired
) {
}

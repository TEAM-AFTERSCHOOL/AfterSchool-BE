package com.teamafterschool.afterschool.domain.auth.dto;

/**
 * 토큰 재발급 서비스의 결과. 두 토큰 모두 컨트롤러에서 HttpOnly 쿠키로 내려주고 응답 바디에는 담지 않는다.
 */
public record ReissueResult(
        String accessToken,
        String refreshToken
) {
}

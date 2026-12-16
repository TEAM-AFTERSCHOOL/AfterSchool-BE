package com.teamafterschool.afterschool.domain.auth.dto;

/**
 * 로그인 응답. initialSetupRequired가 true면 프론트는 초기 설정 화면으로 이동한다.
 */
public record LoginResponse(
        String accessToken,
        String refreshToken,
        boolean initialSetupRequired
) {
}

package com.teamafterschool.afterschool.domain.auth.dto;

/**
 * 로그인 응답. 토큰은 HttpOnly 쿠키로 전달하므로 바디에 담지 않는다. (D-005)
 * initialSetupRequired가 true면 프론트는 초기 설정 화면으로 이동한다.
 */
public record LoginResponse(
        Long id,
        boolean initialSetupRequired
) {

    public static LoginResponse from(LoginResult result) {
        return new LoginResponse(result.id(), result.initialSetupRequired());
    }
}

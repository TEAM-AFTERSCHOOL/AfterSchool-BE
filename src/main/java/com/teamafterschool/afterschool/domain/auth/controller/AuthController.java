package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResponse;
import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.ReissueResult;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.service.AuthService;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import com.teamafterschool.afterschool.global.security.jwt.AccessTokenClaims;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.CurrentSecurityContext;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final TokenCookieProvider tokenCookieProvider;

    // 토큰은 HttpOnly 쿠키로만 내려주고 바디에는 담지 않는다. (D-005)
    @PostMapping("/students/login")
    public ResponseEntity<ApiResponse<LoginResponse>> loginStudent(@Valid @RequestBody StudentLoginRequest request) {
        LoginResult result = authService.loginStudent(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.accessToken(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.refreshToken(result.refreshToken()).toString())
                .body(ApiResponse.ok(LoginResponse.from(result)));
    }

    // 학생·교직원·어드민 공통. 토큰이 잘못되어 401이 나는 경우의 쿠키 삭제는 RestAuthenticationEntryPoint가 맡는다.
    // 액세스 토큰은 다시 파싱하지 않고 인증 필터가 검증해 credentials에 담은 내용을 그대로 쓴다.
    @PostMapping("/auth/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @CurrentSecurityContext(expression = "authentication.credentials") AccessTokenClaims claims,
            @CookieValue(name = TokenCookieProvider.REFRESH_TOKEN, required = false) String refreshToken) {
        authService.logout(claims, refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireAccessToken().toString())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireRefreshToken().toString())
                .body(ApiResponse.ok());
    }

    // 학생·교직원·어드민 공통. 액세스 토큰이 만료된 상태에서 부르므로 인증 없이 접근할 수 있고, 리프레시 토큰 쿠키로만 확인한다.
    // 재발급에 실패해 다시 로그인해야 하면 GlobalExceptionHandler가 토큰 쿠키를 지운다.
    @PostMapping("/auth/reissue")
    public ResponseEntity<ApiResponse<Void>> reissue(
            @CookieValue(name = TokenCookieProvider.REFRESH_TOKEN, required = false) String refreshToken) {
        ReissueResult result = authService.reissue(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.accessToken(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.refreshToken(result.refreshToken()).toString())
                .body(ApiResponse.ok());
    }
}

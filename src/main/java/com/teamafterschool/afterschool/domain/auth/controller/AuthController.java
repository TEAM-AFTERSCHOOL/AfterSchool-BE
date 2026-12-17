package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResponse;
import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.service.AuthService;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final TokenCookieProvider tokenCookieProvider;

    // 토큰은 HttpOnly 쿠키로만 내려주고 바디에는 담지 않는다. (D-005)
    @PostMapping("/student/login")
    public ResponseEntity<ApiResponse<LoginResponse>> loginStudent(@Valid @RequestBody StudentLoginRequest request) {
        LoginResult result = authService.loginStudent(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.accessToken(result.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.refreshToken(result.refreshToken()).toString())
                .body(ApiResponse.ok(LoginResponse.from(result)));
    }
}

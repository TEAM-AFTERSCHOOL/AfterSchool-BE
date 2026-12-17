package com.teamafterschool.afterschool.global.security;

import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 액세스/리프레시 토큰을 담는 HttpOnly 쿠키를 만든다. (D-005)
 * 리프레시 토큰 쿠키는 /auth 경로(refresh, logout)에만 전송되도록 Path를 좁힌다.
 */
@Component
public class TokenCookieProvider {

    public static final String ACCESS_TOKEN = "access_token";
    public static final String REFRESH_TOKEN = "refresh_token";

    private static final String ACCESS_TOKEN_PATH = "/";
    private static final String REFRESH_TOKEN_PATH = "/auth";

    private final AppSecurityProperties.Cookie cookieProperties;
    private final JwtProperties jwtProperties;

    public TokenCookieProvider(AppSecurityProperties securityProperties, JwtProperties jwtProperties) {
        this.cookieProperties = securityProperties.cookie();
        this.jwtProperties = jwtProperties;
    }

    public ResponseCookie accessToken(String token) {
        return build(ACCESS_TOKEN, token, ACCESS_TOKEN_PATH, jwtProperties.accessTokenValidity());
    }

    public ResponseCookie refreshToken(String token) {
        return build(REFRESH_TOKEN, token, REFRESH_TOKEN_PATH, jwtProperties.refreshTokenValidity());
    }

    private ResponseCookie build(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieProperties.secure())
                .sameSite(cookieProperties.sameSite())
                .domain(cookieProperties.domain())
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}

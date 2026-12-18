package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

/**
 * 요청에서 액세스 토큰을 꺼낸다. access_token 쿠키를 우선 읽고, 없으면 Authorization 헤더의 Bearer 토큰을 읽는다. (D-005)
 * 인증 필터와 로그아웃이 같은 토큰을 보도록 한 곳에 둔다.
 */
public final class AccessTokenResolver {

    private static final String BEARER_PREFIX = "Bearer ";

    private AccessTokenResolver() {
    }

    public static String resolve(HttpServletRequest request) {
        String cookieToken = resolveCookieToken(request);
        return cookieToken != null ? cookieToken : resolveHeaderToken(request);
    }

    private static String resolveCookieToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (TokenCookieProvider.ACCESS_TOKEN.equals(cookie.getName())) {
                String value = cookie.getValue();
                return value == null || value.isBlank() ? null : value.trim();
            }
        }
        return null;
    }

    private static String resolveHeaderToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}

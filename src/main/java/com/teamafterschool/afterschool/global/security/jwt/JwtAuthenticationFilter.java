package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.security.AuthUser;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * access_token 쿠키(없으면 Authorization 헤더의 Bearer 토큰)의 액세스 토큰을 검증해 SecurityContext에 AuthUser를 넣는다.
 * 헤더는 Swagger와 테스트용으로 남겨둔다. (D-005)
 * 토큰이 잘못되면 인증 없이 다음 필터로 넘기고, 실패 원인은 요청 속성에 남겨 EntryPoint가 응답 코드를 고르게 한다.
 * 서블릿 필터로 중복 등록되지 않도록 빈이 아니라 SecurityConfig에서 직접 생성한다.
 */
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ERROR_CODE_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".ERROR_CODE";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null) {
            try {
                AuthUser authUser = jwtProvider.parseAccessToken(token);
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(authUser, null, authUser.authorities()));
                SecurityContextHolder.setContext(context);
            } catch (JwtAuthenticationException e) {
                SecurityContextHolder.clearContext();
                request.setAttribute(ERROR_CODE_ATTRIBUTE, e.getErrorCode());
            }
        }
        chain.doFilter(request, response);
    }

    private static String resolveToken(HttpServletRequest request) {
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

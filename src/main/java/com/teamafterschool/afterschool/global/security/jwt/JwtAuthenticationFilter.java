package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.AccessTokenBlacklist;
import com.teamafterschool.afterschool.global.security.AuthUser;
import com.teamafterschool.afterschool.global.security.handler.ErrorResponseWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * access_token 쿠키(없으면 Authorization 헤더의 Bearer 토큰)의 액세스 토큰을 검증해 SecurityContext에 AuthUser를 넣는다.
 * 헤더는 Swagger와 테스트용으로 남겨둔다. (D-005)
 * 토큰이 잘못되거나 로그아웃된 세션이라 블랙리스트에 있으면 인증 없이 다음 필터로 넘기고,
 * 실패 원인은 요청 속성에 남겨 EntryPoint가 응답 코드를 고르게 한다.
 * 블랙리스트를 확인할 수 없으면(Redis 장애) 로그아웃된 토큰이 통과하지 않도록 500으로 요청을 막는다.
 * 검증한 토큰 내용(AccessTokenClaims)은 credentials에 담아, 로그아웃이 토큰을 다시 파싱하지 않고 그대로 쓰게 한다.
 * (다시 파싱하면 그 사이 만료되어 예외가 날 수 있다.)
 * 서블릿 필터로 중복 등록되지 않도록 빈이 아니라 SecurityConfig에서 직접 생성한다.
 */
@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ERROR_CODE_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".ERROR_CODE";

    private final JwtProvider jwtProvider;
    private final AccessTokenBlacklist accessTokenBlacklist;
    private final JsonMapper jsonMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = AccessTokenResolver.resolve(request);
        if (token != null) {
            try {
                authenticate(token);
            } catch (JwtAuthenticationException e) {
                SecurityContextHolder.clearContext();
                request.setAttribute(ERROR_CODE_ATTRIBUTE, e.getErrorCode());
            } catch (DataAccessException e) {
                SecurityContextHolder.clearContext();
                log.error("액세스 토큰 블랙리스트를 조회할 수 없어 요청을 거부합니다.", e);
                ErrorResponseWriter.write(response, jsonMapper, ErrorCode.INTERNAL_SERVER_ERROR);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token) {
        AccessTokenClaims claims = jwtProvider.parseAccessTokenClaims(token);
        if (accessTokenBlacklist.contains(claims.sessionId())) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN);
        }
        AuthUser authUser = claims.authUser();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(authUser, claims, authUser.authorities()));
        SecurityContextHolder.setContext(context);
    }
}

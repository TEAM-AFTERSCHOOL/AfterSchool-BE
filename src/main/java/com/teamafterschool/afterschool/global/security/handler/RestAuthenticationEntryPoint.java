package com.teamafterschool.afterschool.global.security.handler;

import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.SecurityConfig;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import com.teamafterschool.afterschool.global.security.jwt.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 인증 실패 시 401과 ErrorResponse를 내려준다. 토큰 검증 실패 원인이 있으면 그 코드를 쓴다.
 * 로그아웃 요청이 토큰 만료 등으로 401이 되어도 브라우저에 토큰 쿠키가 남지 않도록 쿠키를 삭제한다.
 * HttpOnly 쿠키라 프론트가 직접 지울 수 없기 때문이다.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;
    private final TokenCookieProvider tokenCookieProvider;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        ErrorCode errorCode = request.getAttribute(JwtAuthenticationFilter.ERROR_CODE_ATTRIBUTE)
                instanceof ErrorCode code ? code : ErrorCode.AUTHENTICATION_REQUIRED;
        if (isLogout(request)) {
            response.addHeader(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireAccessToken().toString());
            response.addHeader(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireRefreshToken().toString());
        }
        ErrorResponseWriter.write(response, jsonMapper, errorCode);
    }

    private static boolean isLogout(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return HttpMethod.POST.matches(request.getMethod()) && SecurityConfig.LOGOUT_PATH.equals(path);
    }
}

package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.ReissueResult;
import com.teamafterschool.afterschool.domain.auth.exception.TokenReissueException;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.service.AuthService;
import com.teamafterschool.afterschool.global.config.ClockConfig;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.exception.GlobalExceptionHandler;
import com.teamafterschool.afterschool.global.security.SecurityConfig;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.AccessTokenBlacklist;
import com.teamafterschool.afterschool.global.security.jwt.AccessTokenClaims;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AuthController.class,
        properties = {
                "jwt.secret=test-secret-key-must-be-at-least-256-bits-long-0123456789",
                "jwt.access-token-validity=30m",
                "jwt.refresh-token-validity=14d",
                "app.security.swagger-enabled=false",
                "app.security.allowed-origins=http://localhost:3000",
                "app.security.cookie.secure=true",
                "app.security.cookie.same-site=None"
        })
@Import({SecurityConfig.class, JwtProvider.class, ClockConfig.class, GlobalExceptionHandler.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, TokenCookieProvider.class})
class AuthControllerTest {

    private static final int ACCESS_MAX_AGE = (int) Duration.ofMinutes(30).toSeconds();
    private static final int REFRESH_MAX_AGE = (int) Duration.ofDays(14).toSeconds();

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AuthService authService;

    @MockitoBean
    AccessTokenBlacklist accessTokenBlacklist;

    @Autowired
    JwtProvider jwtProvider;

    @Test
    void 학생_로그인은_토큰을_HttpOnly_쿠키로_내려준다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willReturn(new LoginResult(1L, "access", "refresh", true));

        ResultActions result = mockMvc.perform(post("/api/v1/students/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"password123\"}"));

        result.andExpect(status().isOk());
        expectTokenCookies(result);
    }

    @Test
    void 학생_로그인_응답_바디에는_학생_id와_initialSetupRequired만_있고_토큰은_없다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willReturn(new LoginResult(1L, "access", "refresh", true));

        mockMvc.perform(post("/api/v1/students/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.initialSetupRequired").value(true))
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void 로그인에_실패하면_401_INVALID_CREDENTIALS이고_쿠키를_내려주지_않는다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(post("/api/v1/students/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"홍길동\",\"password\":\"password123\"}",
            "{\"studentNumber\":\"2202\",\"password\":\"password123\"}",
            "{\"studentNumber\":\"2202\",\"name\":\"홍길동\"}",
            "{\"studentNumber\":\"\",\"name\":\"홍길동\",\"password\":\"password123\"}",
            "{\"studentNumber\":\"2202\",\"name\":\"   \",\"password\":\"password123\"}"
    })
    void 필드가_없거나_비어_있으면_400_MISSING_REQUIRED_FIELD이고_로그인을_시도하지_않는다(String body) throws Exception {
        mockMvc.perform(post("/api/v1/students/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("MISSING_REQUIRED_FIELD"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        verify(authService, never()).loginStudent(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"studentNumber\":"})
    void 바디가_없거나_JSON_형식이_잘못되면_400_INVALID_INPUT이다(String body) throws Exception {
        mockMvc.perform(post("/api/v1/students/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(authService, never()).loginStudent(any());
    }

    @Test
    void 허용되지_않은_origin에서의_로그인_요청은_403으로_거부되고_쿠키를_내려주지_않는다() throws Exception {
        mockMvc.perform(post("/api/v1/students/login")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    // --- 로그아웃 ---

    private static final String LOGOUT = "/api/v1/auth/logout";

    @Test
    void 로그아웃하면_200과_data가_null인_ApiResponse를_내려준다() throws Exception {
        String access = jwtProvider.createAccessToken(1L, Role.STUDENT);

        mockMvc.perform(post(LOGOUT)
                        .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, access),
                                new Cookie(TokenCookieProvider.REFRESH_TOKEN, "refresh")))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"success\":true,\"data\":null,\"error\":null}", JsonCompareMode.STRICT));

        ArgumentCaptor<AccessTokenClaims> claims = ArgumentCaptor.forClass(AccessTokenClaims.class);
        verify(authService).logout(claims.capture(), eq("refresh"));
        assertThat(claims.getValue().authUser().userId()).isEqualTo(1L);
        assertThat(claims.getValue().tokenId()).isEqualTo(jwtProvider.parseAccessTokenClaims(access).tokenId());
    }

    @Test
    void 로그아웃하면_액세스_토큰과_리프레시_토큰_쿠키를_삭제한다() throws Exception {
        String access = jwtProvider.createAccessToken(1L, Role.STUDENT);

        expectTokenCookiesCleared(mockMvc.perform(post(LOGOUT)
                .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, access),
                        new Cookie(TokenCookieProvider.REFRESH_TOKEN, "refresh"))))
                .andExpect(status().isOk());
    }

    @Test
    void Authorization_헤더로_로그아웃하면_리프레시_토큰_없이_서비스를_호출한다() throws Exception {
        String access = jwtProvider.createAccessToken(1L, Role.TEACHER);

        mockMvc.perform(post(LOGOUT).header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andExpect(status().isOk());

        verify(authService).logout(any(AccessTokenClaims.class), isNull());
    }

    @Test
    void 만료된_토큰으로_로그아웃하면_401_TOKEN_EXPIRED이고_쿠키는_삭제한다() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties("test-secret-key-must-be-at-least-256-bits-long-0123456789",
                        Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        String expired = past.createAccessToken(1L, Role.STUDENT);

        expectTokenCookiesCleared(mockMvc.perform(post(LOGOUT)
                .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, expired))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));

        verify(authService, never()).logout(any(), any());
    }

    @Test
    void 이미_로그아웃된_토큰으로_로그아웃하면_401_INVALID_TOKEN이고_쿠키는_삭제한다() throws Exception {
        String access = jwtProvider.createAccessToken(1L, Role.STUDENT);
        given(accessTokenBlacklist.contains(any())).willReturn(true);

        expectTokenCookiesCleared(mockMvc.perform(post(LOGOUT)
                .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, access))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));

        verify(authService, never()).logout(any(), any());
    }

    @Test
    void 잘못된_토큰으로_로그아웃하면_401_INVALID_TOKEN이고_쿠키는_삭제한다() throws Exception {
        expectTokenCookiesCleared(mockMvc.perform(post(LOGOUT)
                .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, "not-a-jwt"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void 토큰_없이_로그아웃하면_401_AUTHENTICATION_REQUIRED이고_쿠키는_삭제한다() throws Exception {
        expectTokenCookiesCleared(mockMvc.perform(post(LOGOUT)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    // --- 토큰 재발급 ---

    private static final String REISSUE = "/api/v1/auth/reissue";

    @Test
    void 재발급하면_200과_data가_null인_ApiResponse를_내려주고_새_토큰을_HttpOnly_쿠키로_내려준다() throws Exception {
        given(authService.reissue("old-refresh")).willReturn(new ReissueResult("access", "refresh"));

        ResultActions result = mockMvc.perform(post(REISSUE)
                .cookie(new Cookie(TokenCookieProvider.REFRESH_TOKEN, "old-refresh")));

        result.andExpect(status().isOk())
                .andExpect(content().json("{\"success\":true,\"data\":null,\"error\":null}", JsonCompareMode.STRICT));
        expectTokenCookies(result);
    }

    @Test
    void 만료된_액세스_토큰_쿠키가_있어도_재발급할_수_있다() throws Exception {
        String expired = expiredAccessToken();
        given(authService.reissue("old-refresh")).willReturn(new ReissueResult("access", "refresh"));

        mockMvc.perform(post(REISSUE)
                        .cookie(new Cookie(TokenCookieProvider.ACCESS_TOKEN, expired),
                                new Cookie(TokenCookieProvider.REFRESH_TOKEN, "old-refresh")))
                .andExpect(status().isOk());
    }

    @Test
    void 리프레시_토큰_쿠키가_없으면_null로_서비스를_호출한다() throws Exception {
        given(authService.reissue(isNull()))
                .willThrow(new TokenReissueException(ErrorCode.AUTHENTICATION_REQUIRED));

        expectTokenCookiesCleared(mockMvc.perform(post(REISSUE)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    @ParameterizedTest
    @EnumSource(value = ErrorCode.class, names = {"AUTHENTICATION_REQUIRED", "TOKEN_EXPIRED", "INVALID_TOKEN"})
    void 재발급에_실패하면_401과_에러코드를_내려주고_토큰_쿠키를_삭제한다(ErrorCode errorCode) throws Exception {
        given(authService.reissue(any())).willThrow(new TokenReissueException(errorCode));

        expectTokenCookiesCleared(mockMvc.perform(post(REISSUE)
                .cookie(new Cookie(TokenCookieProvider.REFRESH_TOKEN, "old-refresh"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value(errorCode.name()));
    }

    @Test
    void Redis_장애로_재발급하지_못하면_500이고_쿠키를_지우지_않는다() throws Exception {
        given(authService.reissue(any())).willThrow(new RedisConnectionFailureException("down"));

        mockMvc.perform(post(REISSUE)
                        .cookie(new Cookie(TokenCookieProvider.REFRESH_TOKEN, "old-refresh")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 허용되지_않은_origin에서의_재발급_요청은_403으로_거부되고_쿠키를_내려주지_않는다() throws Exception {
        mockMvc.perform(post(REISSUE)
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .cookie(new Cookie(TokenCookieProvider.REFRESH_TOKEN, "old-refresh")))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        verify(authService, never()).reissue(any());
    }

    @Test
    void 로그인_실패처럼_재발급이_아닌_BusinessException에는_쿠키_삭제_헤더가_없다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(post("/api/v1/students/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    private static String expiredAccessToken() {
        JwtProvider past = new JwtProvider(
                new JwtProperties("test-secret-key-must-be-at-least-256-bits-long-0123456789",
                        Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        return past.createAccessToken(1L, Role.STUDENT);
    }

    private static ResultActions expectTokenCookiesCleared(ResultActions result) throws Exception {
        return result.andExpect(cookie().value(TokenCookieProvider.ACCESS_TOKEN, ""))
                .andExpect(cookie().maxAge(TokenCookieProvider.ACCESS_TOKEN, 0))
                .andExpect(cookie().path(TokenCookieProvider.ACCESS_TOKEN, "/"))
                .andExpect(cookie().value(TokenCookieProvider.REFRESH_TOKEN, ""))
                .andExpect(cookie().maxAge(TokenCookieProvider.REFRESH_TOKEN, 0))
                .andExpect(cookie().path(TokenCookieProvider.REFRESH_TOKEN, "/api/v1/auth"));
    }

    private static void expectTokenCookies(ResultActions result) throws Exception {
        result.andExpect(cookie().value(TokenCookieProvider.ACCESS_TOKEN, "access"))
                .andExpect(cookie().httpOnly(TokenCookieProvider.ACCESS_TOKEN, true))
                .andExpect(cookie().secure(TokenCookieProvider.ACCESS_TOKEN, true))
                .andExpect(cookie().sameSite(TokenCookieProvider.ACCESS_TOKEN, "None"))
                .andExpect(cookie().path(TokenCookieProvider.ACCESS_TOKEN, "/"))
                .andExpect(cookie().maxAge(TokenCookieProvider.ACCESS_TOKEN, ACCESS_MAX_AGE))
                .andExpect(cookie().value(TokenCookieProvider.REFRESH_TOKEN, "refresh"))
                .andExpect(cookie().httpOnly(TokenCookieProvider.REFRESH_TOKEN, true))
                .andExpect(cookie().secure(TokenCookieProvider.REFRESH_TOKEN, true))
                .andExpect(cookie().sameSite(TokenCookieProvider.REFRESH_TOKEN, "None"))
                .andExpect(cookie().path(TokenCookieProvider.REFRESH_TOKEN, "/api/v1/auth"))
                .andExpect(cookie().maxAge(TokenCookieProvider.REFRESH_TOKEN, REFRESH_MAX_AGE));
    }
}

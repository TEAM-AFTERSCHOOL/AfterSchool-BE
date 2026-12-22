package com.teamafterschool.afterschool.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.config.ClockConfig;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(
        controllers = SecurityConfigTest.PingController.class,
        properties = {
                "jwt.secret=" + SecurityConfigTest.SECRET,
                "jwt.access-token-validity=30m",
                "jwt.refresh-token-validity=14d",
                "app.security.swagger-enabled=false",
                "app.security.allowed-origins=http://localhost:3000"
        })
@Import({SecurityConfigTest.PingController.class, SecurityConfig.class, JwtProvider.class, ClockConfig.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, TokenCookieProvider.class})
class SecurityConfigTest {

    static final String SECRET = "test-secret-key-must-be-at-least-256-bits-long-0123456789";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    AccessTokenBlacklist accessTokenBlacklist;

    // --- 공개 경로 ---

    @Test
    void 공개_경로는_토큰_없이_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/students/login"))
                .andExpect(status().isOk());
    }

    @Test
    void 공개_경로는_잘못된_토큰이_있어도_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/students/login").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
                .andExpect(status().isOk());
    }

    @Test
    void 로그아웃은_인증이_필요하다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰_재발급은_액세스_토큰_없이_접근할_수_있다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/reissue"))
                .andExpect(status().isOk());
    }

    @Test
    void 토큰_재발급은_만료된_액세스_토큰_쿠키가_있어도_접근할_수_있다() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));

        mockMvc.perform(post("/api/v1/auth/reissue").cookie(accessCookie(past.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void swagger가_꺼져_있으면_api_docs는_인증이_필요하다() throws Exception {
        mockMvc.perform(get("/v3/api-docs/ping"))
                .andExpect(status().isUnauthorized());
    }

    // --- 401 ---

    @Test
    void 토큰_없이_보호된_경로에_접근하면_401_AUTHENTICATION_REQUIRED() throws Exception {
        mockMvc.perform(get("/api/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void 로그아웃이_아닌_경로의_401에는_쿠키_삭제_헤더가_없다() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 만료된_토큰이면_401_TOKEN_EXPIRED() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        String expired = past.createAccessToken(1L, Role.STUDENT, "sid-1");

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer(expired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void 잘못된_토큰이면_401_INVALID_TOKEN() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void 리프레시_토큰으로_API를_호출하면_401_INVALID_TOKEN() throws Exception {
        String refresh = jwtProvider.createRefreshToken(1L, Role.STUDENT, "sid-1");

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer(refresh)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void Bearer_접두사가_없으면_토큰이_없는_것으로_본다() throws Exception {
        String token = jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1");

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    // --- 블랙리스트 (로그아웃된 세션) ---

    // 로그아웃은 세션 단위로 막으므로, 로그아웃과 경합한 재발급이 같은 세션으로 만든 다른 토큰도 거부된다.
    @Test
    void 로그아웃된_세션의_토큰이면_다른_토큰이라도_401_INVALID_TOKEN() throws Exception {
        String token = jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1");
        given(accessTokenBlacklist.contains("sid-1")).willReturn(true);

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void 블랙리스트에_없는_토큰은_통과한다() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isOk());

        verify(accessTokenBlacklist).contains(any());
    }

    @Test
    void Redis_장애로_블랙리스트를_확인할_수_없으면_요청을_막고_500_INTERNAL_SERVER_ERROR() throws Exception {
        given(accessTokenBlacklist.contains(any())).willThrow(new RedisConnectionFailureException("down"));

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    void 토큰이_없거나_검증에_실패한_요청은_블랙리스트를_조회하지_않는다() throws Exception {
        mockMvc.perform(get("/api/ping"));
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")));

        verify(accessTokenBlacklist, never()).contains(any());
    }

    // --- 역할별 인가 ---

    @Test
    void 로그인한_사용자는_일반_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isOk());
    }

    @Test
    void 학생은_teacher_경로에_접근하면_403_FORBIDDEN() throws Exception {
        mockMvc.perform(get("/api/v1/teachers/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void 교직원은_teacher_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/teachers/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.TEACHER)))
                .andExpect(status().isOk());
    }

    @Test
    void 어드민은_teacher_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/teachers/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void 교직원은_admin_경로에_접근하면_403_FORBIDDEN() throws Exception {
        mockMvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.TEACHER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void 어드민은_admin_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/v1/admin/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    // --- 인증 정보 전달 ---

    @Test
    void 컨트롤러는_AuthenticationPrincipal로_AuthUser를_받는다() throws Exception {
        String token = jwtProvider.createAccessToken(42L, Role.TEACHER, "sid-1");

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(content().string("42:TEACHER"));
    }

    // --- 세션 ---

    @Test
    void 인증에_성공해도_세션을_만들지_않는다() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }

    @Test
    void 인증에_실패해도_세션을_만들지_않는다() throws Exception {
        mockMvc.perform(get("/api/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull());
    }

    // --- 쿠키 인증 ---

    @Test
    void access_token_쿠키로_인증할_수_있다() throws Exception {
        String token = jwtProvider.createAccessToken(42L, Role.STUDENT, "sid-1");

        mockMvc.perform(get("/api/me").cookie(accessCookie(token)))
                .andExpect(status().isOk())
                .andExpect(content().string("42:STUDENT"));
    }

    @Test
    void 쿠키와_헤더가_모두_있으면_쿠키의_토큰을_쓴다() throws Exception {
        String cookieToken = jwtProvider.createAccessToken(42L, Role.STUDENT, "sid-1");
        String headerToken = jwtProvider.createAccessToken(7L, Role.TEACHER, "sid-1");

        mockMvc.perform(get("/api/me")
                        .cookie(accessCookie(cookieToken))
                        .header(HttpHeaders.AUTHORIZATION, bearer(headerToken)))
                .andExpect(status().isOk())
                .andExpect(content().string("42:STUDENT"));
    }

    @Test
    void 잘못된_access_token_쿠키면_401_INVALID_TOKEN() throws Exception {
        mockMvc.perform(get("/api/ping").cookie(accessCookie("not-a-jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void access_token_쿠키에_리프레시_토큰을_넣으면_401_INVALID_TOKEN() throws Exception {
        String refreshToken = jwtProvider.createRefreshToken(1L, Role.STUDENT, "sid-1");

        mockMvc.perform(get("/api/ping").cookie(accessCookie(refreshToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
    }

    @Test
    void 비어_있는_access_token_쿠키는_토큰이_없는_것으로_본다() throws Exception {
        mockMvc.perform(get("/api/ping").cookie(accessCookie("")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));
    }

    // --- CSRF (Origin 검증) ---

    @Test
    void 허용되지_않은_origin의_쿠키_인증_POST는_403으로_거부된다() throws Exception {
        mockMvc.perform(post("/api/ping")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .cookie(accessCookie(jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void origin이_null인_쿠키_인증_POST는_403으로_거부된다() throws Exception {
        mockMvc.perform(post("/api/ping")
                        .header(HttpHeaders.ORIGIN, "null")
                        .cookie(accessCookie(jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void 허용된_origin의_쿠키_인증_POST는_통과한다() throws Exception {
        mockMvc.perform(post("/api/ping")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .cookie(accessCookie(jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void API와_같은_origin의_POST는_통과한다() throws Exception {
        mockMvc.perform(post("/api/ping")
                        .header(HttpHeaders.ORIGIN, "http://localhost")
                        .cookie(accessCookie(jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void origin이_없는_POST는_브라우저_요청이_아니므로_통과한다() throws Exception {
        mockMvc.perform(post("/api/ping")
                        .cookie(accessCookie(jwtProvider.createAccessToken(1L, Role.STUDENT, "sid-1"))))
                .andExpect(status().isOk());
    }

    @Test
    void 허용되지_않은_origin의_공개_경로_POST도_403으로_거부된다() throws Exception {
        mockMvc.perform(post("/api/v1/students/login").header(HttpHeaders.ORIGIN, "http://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 허용되지_않은_origin의_토큰_재발급은_403으로_거부된다() throws Exception {
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .cookie(new Cookie(TokenCookieProvider.REFRESH_TOKEN, "refresh")))
                .andExpect(status().isForbidden());
    }

    // --- CORS ---

    @Test
    void 허용된_origin의_preflight는_통과한다() throws Exception {
        mockMvc.perform(options("/api/ping")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
    }

    @Test
    void 허용되지_않은_origin의_preflight는_거부된다() throws Exception {
        mockMvc.perform(options("/api/ping")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    private String tokenOf(Role role) {
        return bearer(jwtProvider.createAccessToken(1L, role, "sid-1"));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static Cookie accessCookie(String token) {
        return new Cookie(TokenCookieProvider.ACCESS_TOKEN, token);
    }

    @RestController
    static class PingController {

        @GetMapping({"/api/v1/students/login", "/api/ping", "/api/v1/teachers/ping", "/api/v1/admin/ping", "/v3/api-docs/ping"})
        String ping() {
            return "ok";
        }

        @PostMapping({"/api/v1/students/login", "/api/v1/auth/logout", "/api/v1/auth/reissue", "/api/ping"})
        String postPing() {
            return "ok";
        }

        @GetMapping("/api/me")
        String me(@AuthenticationPrincipal AuthUser authUser) {
            return authUser.userId() + ":" + authUser.role();
        }
    }
}

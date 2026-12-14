package com.teamafterschool.afterschool.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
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
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class SecurityConfigTest {

    static final String SECRET = "test-secret-key-must-be-at-least-256-bits-long-0123456789";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtProvider jwtProvider;

    // --- 공개 경로 ---

    @Test
    void auth_경로는_토큰_없이_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/auth/ping"))
                .andExpect(status().isOk());
    }

    @Test
    void auth_경로는_잘못된_토큰이_있어도_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/auth/ping").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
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
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void 만료된_토큰이면_401_EXPIRED_TOKEN() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        String expired = past.createAccessToken(1L, Role.STUDENT);

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer(expired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("EXPIRED_TOKEN"));
    }

    @Test
    void 잘못된_토큰이면_401_INVALID_TOKEN() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void 리프레시_토큰으로_API를_호출하면_401_INVALID_TOKEN() throws Exception {
        String refresh = jwtProvider.createRefreshToken(1L);

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, bearer(refresh)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    void Bearer_접두사가_없으면_토큰이_없는_것으로_본다() throws Exception {
        String token = jwtProvider.createAccessToken(1L, Role.STUDENT);

        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    // --- 역할별 인가 ---

    @Test
    void 로그인한_사용자는_일반_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/api/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isOk());
    }

    @Test
    void 학생은_teacher_경로에_접근하면_403_ACCESS_DENIED() throws Exception {
        mockMvc.perform(get("/teacher/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.STUDENT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void 교직원은_teacher_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/teacher/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.TEACHER)))
                .andExpect(status().isOk());
    }

    @Test
    void 어드민은_teacher_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/teacher/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    @Test
    void 교직원은_admin_경로에_접근하면_403_ACCESS_DENIED() throws Exception {
        mockMvc.perform(get("/admin/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.TEACHER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void 어드민은_admin_경로에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/admin/ping").header(HttpHeaders.AUTHORIZATION, tokenOf(Role.ADMIN)))
                .andExpect(status().isOk());
    }

    // --- 인증 정보 전달 ---

    @Test
    void 컨트롤러는_AuthenticationPrincipal로_AuthUser를_받는다() throws Exception {
        String token = jwtProvider.createAccessToken(42L, Role.TEACHER);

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
        return bearer(jwtProvider.createAccessToken(1L, role));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @RestController
    static class PingController {

        @GetMapping({"/auth/ping", "/api/ping", "/teacher/ping", "/admin/ping", "/v3/api-docs/ping"})
        String ping() {
            return "ok";
        }

        @GetMapping("/api/me")
        String me(@AuthenticationPrincipal AuthUser authUser) {
            return authUser.userId() + ":" + authUser.role();
        }
    }
}

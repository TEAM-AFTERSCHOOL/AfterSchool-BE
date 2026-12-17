package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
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
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @Test
    void 학생_로그인은_토큰을_HttpOnly_쿠키로_내려준다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willReturn(new LoginResult(1L, "access", "refresh", true));

        ResultActions result = mockMvc.perform(post("/auth/student/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"password123\"}"));

        result.andExpect(status().isOk());
        expectTokenCookies(result);
    }

    @Test
    void 학생_로그인_응답_바디에는_학생_id와_initialSetupRequired만_있고_토큰은_없다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willReturn(new LoginResult(1L, "access", "refresh", true));

        mockMvc.perform(post("/auth/student/login")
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

        mockMvc.perform(post("/auth/student/login")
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
    void 필드가_없거나_비어_있으면_400_INVALID_INPUT이고_로그인을_시도하지_않는다(String body) throws Exception {
        mockMvc.perform(post("/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        verify(authService, never()).loginStudent(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"studentNumber\":"})
    void 바디가_없거나_JSON_형식이_잘못되면_400_INVALID_INPUT이다(String body) throws Exception {
        mockMvc.perform(post("/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(authService, never()).loginStudent(any());
    }

    @Test
    void 허용되지_않은_origin에서의_로그인_요청은_403으로_거부되고_쿠키를_내려주지_않는다() throws Exception {
        mockMvc.perform(post("/auth/student/login")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"name\":\"홍길동\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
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
                .andExpect(cookie().path(TokenCookieProvider.REFRESH_TOKEN, "/auth"))
                .andExpect(cookie().maxAge(TokenCookieProvider.REFRESH_TOKEN, REFRESH_MAX_AGE));
    }
}

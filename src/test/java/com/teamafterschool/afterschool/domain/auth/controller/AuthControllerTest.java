package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResponse;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.dto.TeacherLoginRequest;
import com.teamafterschool.afterschool.domain.auth.service.AuthService;
import com.teamafterschool.afterschool.global.config.ClockConfig;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.exception.GlobalExceptionHandler;
import com.teamafterschool.afterschool.global.security.SecurityConfig;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AuthController.class,
        properties = {
                "jwt.secret=test-secret-key-must-be-at-least-256-bits-long-0123456789",
                "jwt.access-token-validity=30m",
                "jwt.refresh-token-validity=14d",
                "app.security.swagger-enabled=false",
                "app.security.allowed-origins=http://localhost:3000"
        })
@Import({SecurityConfig.class, JwtProvider.class, ClockConfig.class, GlobalExceptionHandler.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class AuthControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AuthService authService;

    @Test
    void 학생_로그인은_토큰_없이_호출할_수_있고_ApiResponse로_토큰을_반환한다() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willReturn(new LoginResponse("access", "refresh", true));

        mockMvc.perform(post("/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("access"))
                .andExpect(jsonPath("$.data.refreshToken").value("refresh"))
                .andExpect(jsonPath("$.data.initialSetupRequired").value(true))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void 교직원_로그인은_토큰_없이_호출할_수_있다() throws Exception {
        given(authService.loginTeacher(any(TeacherLoginRequest.class)))
                .willReturn(new LoginResponse("access", "refresh", false));

        mockMvc.perform(post("/auth/teacher/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"teacher@dsm.hs.kr\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.initialSetupRequired").value(false));
    }

    @Test
    void 로그인에_실패하면_401_INVALID_CREDENTIALS() throws Exception {
        given(authService.loginStudent(any(StudentLoginRequest.class)))
                .willThrow(new BusinessException(ErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(post("/auth/student/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"2202\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }
}

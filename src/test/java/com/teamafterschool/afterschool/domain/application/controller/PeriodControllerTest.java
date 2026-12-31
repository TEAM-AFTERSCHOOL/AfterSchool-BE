package com.teamafterschool.afterschool.domain.application.controller;

import com.teamafterschool.afterschool.domain.application.dto.OpenPeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodResponse;
import com.teamafterschool.afterschool.domain.application.entity.PeriodStatus;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import com.teamafterschool.afterschool.domain.application.service.PeriodService;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.config.ClockConfig;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.exception.GlobalExceptionHandler;
import com.teamafterschool.afterschool.global.security.AccessTokenBlacklist;
import com.teamafterschool.afterschool.global.security.SecurityConfig;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = PeriodController.class,
        properties = {
                "jwt.secret=" + PeriodControllerTest.SECRET,
                "jwt.access-token-validity=30m",
                "jwt.refresh-token-validity=14d",
                "app.security.swagger-enabled=false",
                "app.security.allowed-origins=http://localhost:3000",
                "app.security.cookie.secure=true",
                "app.security.cookie.same-site=None"
        })
@Import({SecurityConfig.class, JwtProvider.class, ClockConfig.class, GlobalExceptionHandler.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, TokenCookieProvider.class})
class PeriodControllerTest {

    static final String SECRET = "test-secret-key-must-be-at-least-256-bits-long-0123456789";
    private static final String PERIODS = "/api/v1/periods";
    private static final String ADMIN_PERIODS = "/api/v1/admin/periods";
    private static final LocalDateTime START_AT = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
    private static final LocalDateTime END_AT = LocalDateTime.of(2026, 3, 4, 18, 0, 0);

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PeriodService periodService;

    @MockitoBean
    AccessTokenBlacklist accessTokenBlacklist;

    @Autowired
    JwtProvider jwtProvider;

    // --- GET /api/v1/periods/{type} ---

    @ParameterizedTest
    @EnumSource(PeriodType.class)
    void 신청과_설문_기간을_조회하고_명세서_형식으로_응답받는다(PeriodType type) throws Exception {
        given(periodService.getPeriod(type))
                .willReturn(new PeriodResponse(START_AT, END_AT, PeriodStatus.OPEN));

        mockMvc.perform(get(PERIODS + "/" + type.name())
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.STUDENT)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "success": true,
                          "data": {
                            "startAt": "2026-03-02T09:00:00",
                            "endAt": "2026-03-04T18:00:00",
                            "status": "OPEN"
                          },
                          "error": null
                        }
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void 로그인한_모든_역할이_조회할_수_있다(Role role) throws Exception {
        given(periodService.getPeriod(PeriodType.APPLICATION))
                .willReturn(new PeriodResponse(START_AT, END_AT, PeriodStatus.BEFORE));

        mockMvc.perform(get(PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(role)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BEFORE"));
    }

    @Test
    void 기간이_설정되지_않았으면_404_PERIOD_NOT_SET() throws Exception {
        given(periodService.getPeriod(PeriodType.APPLICATION))
                .willThrow(new BusinessException(ErrorCode.PERIOD_NOT_SET));

        mockMvc.perform(get(PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.STUDENT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("PERIOD_NOT_SET"));
    }

    @Test
    void 조회에서_잘못된_type이면_400_INVALID_INPUT() throws Exception {
        mockMvc.perform(get(PERIODS + "/UNKNOWN")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.STUDENT)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(periodService, never()).getPeriod(any());
    }

    @Test
    void 조회에서_만료된_토큰이면_401_TOKEN_EXPIRED() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        String expired = past.createAccessToken(1L, Role.STUDENT, "sid-1");

        mockMvc.perform(get(PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));

        verify(periodService, never()).getPeriod(any());
    }

    @Test
    void 조회에서_인증_없이_요청하면_401_AUTHENTICATION_REQUIRED() throws Exception {
        mockMvc.perform(get(PERIODS + "/APPLICATION"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        verify(periodService, never()).getPeriod(any());
    }

    // --- PUT /api/v1/admin/periods/{type} ---

    @ParameterizedTest
    @EnumSource(PeriodType.class)
    void 어드민은_신청과_설문_기간을_설정하고_명세서_형식으로_응답받는다(PeriodType type) throws Exception {
        LocalDateTime startAt = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 3, 4, 18, 0, 0);
        given(periodService.setPeriod(eq(type), eq(new PeriodRequest(startAt, endAt))))
                .willReturn(new PeriodResponse(startAt, endAt, PeriodStatus.BEFORE));

        mockMvc.perform(put(ADMIN_PERIODS + "/" + type.name())
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "success": true,
                          "data": {
                            "startAt": "2026-03-02T09:00:00",
                            "endAt": "2026-03-04T18:00:00",
                            "status": "BEFORE"
                          },
                          "error": null
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void 초가_생략된_ISO_일시도_요청으로_허용하고_응답은_초까지_포함한다() throws Exception {
        LocalDateTime startAt = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 3, 4, 18, 0, 0);
        given(periodService.setPeriod(eq(PeriodType.APPLICATION), eq(new PeriodRequest(startAt, endAt))))
                .willReturn(new PeriodResponse(startAt, endAt, PeriodStatus.BEFORE));

        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-02T09:00\",\"endAt\":\"2026-03-04T18:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startAt").value("2026-03-02T09:00:00"))
                .andExpect(jsonPath("$.data.endAt").value("2026-03-04T18:00:00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"startAt\":\"2026-03-02T09:00:00\"}",
            "{\"endAt\":\"2026-03-04T18:00:00\"}",
            "{\"startAt\":null,\"endAt\":\"2026-03-04T18:00:00\"}",
            "{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":null}"
    })
    void 시작이나_종료_일시가_누락되면_400_MISSING_REQUIRED_FIELD(String body) throws Exception {
        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("MISSING_REQUIRED_FIELD"));

        verify(periodService, never()).setPeriod(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{\"startAt\":\"2026-03-02\",\"endAt\":\"2026-03-04T18:00:00\"}",
            "{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":\"2026-03-04\"}",
            "{\"startAt\":\"invalid\",\"endAt\":\"2026-03-04T18:00:00\"}"
    })
    void 바디가_없거나_시간이_누락된_잘못된_형식이면_400_INVALID_INPUT(String body) throws Exception {
        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(periodService, never()).setPeriod(any(), any());
    }

    @Test
    void 잘못된_type이면_400_INVALID_INPUT() throws Exception {
        mockMvc.perform(put(ADMIN_PERIODS + "/UNKNOWN")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(periodService, never()).setPeriod(any(), any());
    }

    @Test
    void 종료_일시가_시작_일시보다_빠르거나_같으면_400_INVALID_PERIOD() throws Exception {
        given(periodService.setPeriod(eq(PeriodType.APPLICATION), any(PeriodRequest.class)))
                .willThrow(new BusinessException(ErrorCode.INVALID_PERIOD));

        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-04T18:00:00\",\"endAt\":\"2026-03-02T09:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_PERIOD"));
    }

    // --- POST /api/v1/admin/periods/{type}/open ---

    @Test
    void 지금_열기에_성공하면_200과_OPEN_상태를_반환한다() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 3, 2, 10, 30, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 3, 4, 18, 0, 0);
        given(periodService.openPeriod(eq(PeriodType.SURVEY), eq(new OpenPeriodRequest(endAt))))
                .willReturn(new PeriodResponse(now, endAt, PeriodStatus.OPEN));

        mockMvc.perform(post(ADMIN_PERIODS + "/SURVEY/open")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "success": true,
                          "data": {
                            "startAt": "2026-03-02T10:30:00",
                            "endAt": "2026-03-04T18:00:00",
                            "status": "OPEN"
                          },
                          "error": null
                        }
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"endAt\":null}"})
    void 지금_열기에서_만료일이_누락되면_400_MISSING_REQUIRED_FIELD(String body) throws Exception {
        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/open")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("MISSING_REQUIRED_FIELD"));

        verify(periodService, never()).openPeriod(any(), any());
    }

    @Test
    void 지금_열기에서_만료일이_현재_시각보다_빠르거나_같으면_400_INVALID_PERIOD() throws Exception {
        given(periodService.openPeriod(eq(PeriodType.APPLICATION), any(OpenPeriodRequest.class)))
                .willThrow(new BusinessException(ErrorCode.INVALID_PERIOD));

        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/open")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endAt\":\"2026-03-01T00:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_PERIOD"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{\"endAt\":\"2026-03-04\"}"})
    void 지금_열기에서_바디가_없거나_형식이_잘못되면_400_INVALID_INPUT(String body) throws Exception {
        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/open")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        verify(periodService, never()).openPeriod(any(), any());
    }

    // --- POST /api/v1/admin/periods/{type}/close ---

    @Test
    void 지금_닫기에_성공하면_200과_CLOSED_상태를_반환한다() throws Exception {
        LocalDateTime startAt = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
        LocalDateTime closedAt = LocalDateTime.of(2026, 3, 3, 12, 0, 0);
        given(periodService.closePeriod(PeriodType.APPLICATION))
                .willReturn(new PeriodResponse(startAt, closedAt, PeriodStatus.CLOSED));

        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/close")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "success": true,
                          "data": {
                            "startAt": "2026-03-02T09:00:00",
                            "endAt": "2026-03-03T12:00:00",
                            "status": "CLOSED"
                          },
                          "error": null
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void 기간이_없을_때_지금_닫기는_404_PERIOD_NOT_SET() throws Exception {
        given(periodService.closePeriod(PeriodType.APPLICATION))
                .willThrow(new BusinessException(ErrorCode.PERIOD_NOT_SET));

        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/close")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("PERIOD_NOT_SET"))
                .andExpect(jsonPath("$.error.message").value("기간이 설정되지 않았습니다."));
    }

    @Test
    void OPEN_상태가_아닐_때_지금_닫기는_409_PERIOD_NOT_OPEN() throws Exception {
        given(periodService.closePeriod(PeriodType.SURVEY))
                .willThrow(new BusinessException(ErrorCode.PERIOD_NOT_OPEN));

        mockMvc.perform(post(ADMIN_PERIODS + "/SURVEY/close")
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("PERIOD_NOT_OPEN"));
    }

    // --- 지금 열기 / 닫기 공통 에러 ---

    @ParameterizedTest
    @ValueSource(strings = {"open", "close"})
    void 지금_열기와_닫기에서_잘못된_type이면_400_INVALID_INPUT(String action) throws Exception {
        mockMvc.perform(post(ADMIN_PERIODS + "/UNKNOWN/" + action)
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "close"})
    void 어드민이_아니면_지금_열기와_닫기는_403_FORBIDDEN(String action) throws Exception {
        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/" + action)
                        .header(HttpHeaders.AUTHORIZATION, bearer(Role.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    // --- 어드민 API 인증 / 인가 ---

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"STUDENT", "TEACHER"})
    void 어드민이_아니면_403_FORBIDDEN(Role role) throws Exception {
        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        verify(periodService, never()).setPeriod(any(), any());
    }

    @Test
    void 만료된_토큰이면_401_TOKEN_EXPIRED() throws Exception {
        JwtProvider past = new JwtProvider(
                new JwtProperties(SECRET,
                        Duration.ofMinutes(30), Duration.ofDays(14)),
                Clock.fixed(Instant.now().minus(Duration.ofHours(1)), ZoneOffset.UTC));
        String expired = past.createAccessToken(1L, Role.ADMIN, "sid-1");

        mockMvc.perform(put(ADMIN_PERIODS + "/APPLICATION")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startAt\":\"2026-03-02T09:00:00\",\"endAt\":\"2026-03-04T18:00:00\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));

        verify(periodService, never()).setPeriod(any(), any());
    }

    @Test
    void 인증_없이_요청하면_401_AUTHENTICATION_REQUIRED() throws Exception {
        mockMvc.perform(post(ADMIN_PERIODS + "/APPLICATION/close"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        verify(periodService, never()).closePeriod(any());
    }

    private String bearer(Role role) {
        return "Bearer " + jwtProvider.createAccessToken(1L, role, "sid-1");
    }
}

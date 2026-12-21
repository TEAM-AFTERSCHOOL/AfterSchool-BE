package com.teamafterschool.afterschool.global.exception;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamafterschool.afterschool.domain.auth.exception.TokenReissueException;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import com.teamafterschool.afterschool.global.security.AppSecurityProperties;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler(new TokenCookieProvider(
                    new AppSecurityProperties(false, List.of(), null),
                    new JwtProperties("secret", Duration.ofMinutes(30), Duration.ofDays(14)))))
            .build();

    @Test
    void 비즈니스_예외는_ErrorCode의_상태와_실패_응답으로_변환된다() throws Exception {
        mockMvc.perform(get("/test/invalid-input"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(ErrorCode.INVALID_INPUT.getMessage()));
    }

    @Test
    void 비즈니스_예외에는_쿠키_삭제_헤더가_없다() throws Exception {
        mockMvc.perform(get("/test/invalid-input"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void 토큰_재발급_예외는_ErrorCode의_상태로_응답하고_토큰_쿠키를_삭제한다() throws Exception {
        mockMvc.perform(get("/test/token-reissue"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"))
                .andExpect(cookie().value(TokenCookieProvider.ACCESS_TOKEN, ""))
                .andExpect(cookie().maxAge(TokenCookieProvider.ACCESS_TOKEN, 0))
                .andExpect(cookie().path(TokenCookieProvider.ACCESS_TOKEN, "/"))
                .andExpect(cookie().value(TokenCookieProvider.REFRESH_TOKEN, ""))
                .andExpect(cookie().maxAge(TokenCookieProvider.REFRESH_TOKEN, 0))
                .andExpect(cookie().path(TokenCookieProvider.REFRESH_TOKEN, "/api/v1/auth"));
    }

    @Test
    void 응답_상태는_ErrorCode에_정의된_상태를_따른다() throws Exception {
        mockMvc.perform(get("/test/access-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void 서버_오류_ErrorCode도_같은_형식으로_응답한다() throws Exception {
        mockMvc.perform(get("/test/internal-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INTERNAL_SERVER_ERROR"));
    }

    @Test
    void 예외가_없으면_성공_응답이_그대로_반환된다() throws Exception {
        mockMvc.perform(get("/test/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("hello"))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    void 필수값이_비어_있으면_400_MISSING_REQUIRED_FIELD와_실패한_필드를_안내한다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" \",\"code\":\"1234\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("MISSING_REQUIRED_FIELD"))
                .andExpect(jsonPath("$.error.message").value(startsWith("title: ")));
    }

    @Test
    void 필수값_외의_검증에_실패하면_400_INVALID_INPUT이다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"제목\",\"code\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(startsWith("code: ")));
    }

    @Test
    void 필수값_누락과_다른_검증_실패가_섞이면_400_INVALID_INPUT이다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" \",\"code\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    void 요청_바디를_읽을_수_없으면_400_INVALID_INPUT이다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(ErrorCode.INVALID_INPUT.getMessage()));
    }

    @Test
    void 필수_파라미터가_없으면_400_INVALID_INPUT과_파라미터_이름을_안내한다() throws Exception {
        mockMvc.perform(get("/test/param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(startsWith("page: ")));
    }

    @Test
    void 파라미터_타입이_맞지_않으면_400_INVALID_INPUT과_파라미터_이름을_안내한다() throws Exception {
        mockMvc.perform(get("/test/path/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(startsWith("id: ")));
    }

    @Test
    void 없는_경로는_404_NOT_FOUND이다() throws Exception {
        mockMvc.perform(get("/test/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value(ErrorCode.NOT_FOUND.getMessage()));
    }

    @Test
    void 지원하지_않는_메서드는_405_METHOD_NOT_ALLOWED와_Allow_헤더를_응답한다() throws Exception {
        mockMvc.perform(post("/test/ok"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void 지원하지_않는_Content_Type은_415_UNSUPPORTED_MEDIA_TYPE이다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("title"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void 처리하지_않은_예외는_500_INTERNAL_SERVER_ERROR이고_예외_메시지를_노출하지_않는다() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.error.message").value(ErrorCode.INTERNAL_SERVER_ERROR.getMessage()));
    }

    // 폴백 핸들러의 ErrorResponse 분기: HTTP 상태는 예외의 상태를 유지하고, error.code는 ErrorCode.from으로 변환한다.
    // 401/403/404/405/415는 개별 ErrorCode, 그 외 4xx는 INVALID_INPUT, 5xx는 INTERNAL_SERVER_ERROR.
    @ParameterizedTest(name = "{0} -> {1} {2}")
    @CsvSource({
            "status-404,          404, NOT_FOUND",
            "status-405,          405, METHOD_NOT_ALLOWED",
            "status-415,          415, UNSUPPORTED_MEDIA_TYPE",
            "status-409,          409, INVALID_INPUT",
            "status-401,          401, AUTHENTICATION_REQUIRED",
            "status-403,          403, FORBIDDEN",
            "status-503,          503, INTERNAL_SERVER_ERROR",
            "not-acceptable,      406, INVALID_INPUT",
            "max-upload-size,     413, INVALID_INPUT",
            "async-timeout,       503, INTERNAL_SERVER_ERROR"
    })
    void 목록에_없는_Spring_예외는_상태_코드를_유지하고_ErrorCode로_변환된다(
            String type, int expectedStatus, String expectedCode) throws Exception {
        mockMvc.perform(get("/test/error-response/{type}", type))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value(expectedCode))
                .andExpect(jsonPath("$.error.message").value(ErrorCode.valueOf(expectedCode).getMessage()));
    }

    @Test
    void 목록에_없는_Spring_예외의_응답_헤더를_유지한다() throws Exception {
        // HttpMediaTypeNotAcceptableException은 지원하는 미디어 타입을 Accept 헤더로 알려준다.
        mockMvc.perform(get("/test/error-response/{type}", "not-acceptable"))
                .andExpect(status().isNotAcceptable())
                .andExpect(header().string("Accept", MediaType.APPLICATION_JSON_VALUE));
    }

    @Test
    void Spring_Security_예외는_처리하지_않고_다시_던진다() {
        assertThatThrownBy(() -> mockMvc.perform(get("/test/security-denied")))
                .hasCauseInstanceOf(AccessDeniedException.class);
    }

    @Test
    void ErrorCode_없이_비즈니스_예외를_만들_수_없다() {
        assertThatThrownBy(() -> new BusinessException(null))
                .isInstanceOf(NullPointerException.class);
    }

    @RestController
    static class TestController {

        @GetMapping("/test/invalid-input")
        ApiResponse<Void> invalidInput() {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }

        @GetMapping("/test/token-reissue")
        ApiResponse<Void> tokenReissue() {
            throw new TokenReissueException(ErrorCode.INVALID_TOKEN);
        }

        @GetMapping("/test/access-denied")
        ApiResponse<Void> accessDenied() {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        @GetMapping("/test/internal-error")
        ApiResponse<Void> internalError() {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR);
        }

        @GetMapping("/test/unexpected")
        ApiResponse<Void> unexpected() {
            throw new IllegalStateException("내부 상태 노출 금지");
        }

        // 핸들러 목록에 없고 Spring의 ErrorResponse를 구현한 예외를 던진다.
        @GetMapping("/test/error-response/{type}")
        ApiResponse<Void> errorResponse(@PathVariable String type) throws Exception {
            throw switch (type) {
                case "status-404" -> new ResponseStatusException(HttpStatus.NOT_FOUND);
                case "status-405" -> new ResponseStatusException(HttpStatus.METHOD_NOT_ALLOWED);
                case "status-415" -> new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
                case "status-409" -> new ResponseStatusException(HttpStatus.CONFLICT);
                case "status-401" -> new ResponseStatusException(HttpStatus.UNAUTHORIZED);
                case "status-403" -> new ResponseStatusException(HttpStatus.FORBIDDEN);
                case "status-503" -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
                case "not-acceptable" -> new HttpMediaTypeNotAcceptableException(List.of(MediaType.APPLICATION_JSON));
                case "max-upload-size" -> new MaxUploadSizeExceededException(1024);
                case "async-timeout" -> new AsyncRequestTimeoutException();
                default -> new IllegalArgumentException(type);
            };
        }

        @GetMapping("/test/security-denied")
        ApiResponse<Void> securityDenied() {
            throw new AccessDeniedException("denied");
        }

        @GetMapping("/test/ok")
        ApiResponse<String> ok() {
            return ApiResponse.ok("hello");
        }

        @PostMapping("/test/valid")
        ApiResponse<Void> valid(@Valid @RequestBody ValidRequest request) {
            return ApiResponse.ok();
        }

        @GetMapping("/test/param")
        ApiResponse<Integer> param(@RequestParam int page) {
            return ApiResponse.ok(page);
        }

        @GetMapping("/test/path/{id}")
        ApiResponse<Long> path(@PathVariable Long id) {
            return ApiResponse.ok(id);
        }
    }

    record ValidRequest(@NotBlank String title, @Size(min = 4) String code) {
    }
}

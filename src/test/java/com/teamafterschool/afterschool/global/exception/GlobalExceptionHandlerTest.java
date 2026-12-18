package com.teamafterschool.afterschool.global.exception;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamafterschool.afterschool.global.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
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

        @GetMapping("/test/access-denied")
        ApiResponse<Void> accessDenied() {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        @GetMapping("/test/internal-error")
        ApiResponse<Void> internalError() {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR);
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

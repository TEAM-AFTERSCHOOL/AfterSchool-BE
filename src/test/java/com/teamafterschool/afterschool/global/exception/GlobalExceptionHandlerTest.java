package com.teamafterschool.afterschool.global.exception;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamafterschool.afterschool.global.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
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
    void Valid_검증에_실패하면_400_INVALID_INPUT과_실패한_필드를_안내한다() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.message").value(startsWith("title: ")));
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
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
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
    }

    record ValidRequest(@NotBlank String title) {
    }
}

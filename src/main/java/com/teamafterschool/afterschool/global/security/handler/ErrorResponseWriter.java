package com.teamafterschool.afterschool.global.security.handler;

import com.teamafterschool.afterschool.global.common.ApiResponse;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import tools.jackson.databind.json.JsonMapper;

/** 필터 단계(인증 실패, 인가 실패, 인증 필터 오류)의 에러를 컨트롤러와 같은 ApiResponse.fail 형식으로 쓴다. */
public final class ErrorResponseWriter {

    private ErrorResponseWriter() {
    }

    public static void write(HttpServletResponse response, JsonMapper jsonMapper, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(ApiResponse.fail(errorCode)));
    }
}

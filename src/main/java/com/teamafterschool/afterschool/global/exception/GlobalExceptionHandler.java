package com.teamafterschool.afterschool.global.exception;

import com.teamafterschool.afterschool.global.common.ApiResponse;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException e) {
        ErrorCode errorCode = e.getErrorCode();

        if (errorCode.getStatus().is5xxServerError()) {
            log.error("BusinessException: {}", errorCode.name(), e);
        } else {
            log.warn("BusinessException: {}", errorCode.name());
        }

        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode));
    }

    private static final Set<String> REQUIRED_CONSTRAINTS = Set.of("NotBlank", "NotNull", "NotEmpty");

    // @Valid 검증 실패. 어떤 필드가 잘못됐는지 메시지로 알려준다. (예: "name: 공백일 수 없습니다")
    // 필수값 누락만 있으면 MISSING_REQUIRED_FIELD, 그 외 검증 실패가 섞이면 INVALID_INPUT.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException e) {
        List<FieldError> fieldErrors = e.getBindingResult().getFieldErrors();
        String message = fieldErrors.stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining(", "));
        log.warn("MethodArgumentNotValidException: {}", message);

        boolean onlyMissing = !fieldErrors.isEmpty() && fieldErrors.stream()
                .allMatch(error -> REQUIRED_CONSTRAINTS.contains(error.getCode()));
        ErrorCode errorCode = onlyMissing ? ErrorCode.MISSING_REQUIRED_FIELD : ErrorCode.INVALID_INPUT;
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode, message));
    }

    // 바디가 없거나 JSON 형식이 잘못된 요청. 파싱 오류 내용은 응답에 노출하지 않는다.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("HttpMessageNotReadableException: {}", e.getMessage());

        ErrorCode errorCode = ErrorCode.INVALID_INPUT;
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode));
    }
}

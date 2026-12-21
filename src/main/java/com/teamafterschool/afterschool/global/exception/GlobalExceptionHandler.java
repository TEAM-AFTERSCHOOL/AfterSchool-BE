package com.teamafterschool.afterschool.global.exception;

import com.teamafterschool.afterschool.domain.auth.exception.TokenReissueException;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import com.teamafterschool.afterschool.global.security.TokenCookieProvider;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final TokenCookieProvider tokenCookieProvider;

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

    // 토큰 재발급에 실패해 다시 로그인해야 하는 경우. 토큰 쿠키를 지운다. HttpOnly 쿠키라 프론트가 직접 지울 수 없다.
    // BusinessException의 하위 클래스라 위 핸들러보다 이 핸들러가 먼저 적용된다.
    @ExceptionHandler(TokenReissueException.class)
    public ResponseEntity<ApiResponse<Void>> handleTokenReissueException(TokenReissueException e) {
        ErrorCode errorCode = e.getErrorCode();
        log.warn("TokenReissueException: {}", errorCode.name());

        return ResponseEntity.status(errorCode.getStatus())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireAccessToken().toString())
                .header(HttpHeaders.SET_COOKIE, tokenCookieProvider.expireRefreshToken().toString())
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

    // 필수 쿼리 파라미터 누락. (예: "page: 필수 파라미터가 없습니다")
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingServletRequestParameter(
            MissingServletRequestParameterException e) {
        String message = e.getParameterName() + ": 필수 파라미터가 없습니다";
        log.warn("MissingServletRequestParameterException: {}", message);

        ErrorCode errorCode = ErrorCode.INVALID_INPUT;
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode, message));
    }

    // 경로 변수, 쿼리 파라미터의 타입 변환 실패. (예: "id: 형식이 올바르지 않습니다")
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException e) {
        String message = e.getName() + ": 형식이 올바르지 않습니다";
        log.warn("MethodArgumentTypeMismatchException: {}", message);

        ErrorCode errorCode = ErrorCode.INVALID_INPUT;
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode, message));
    }

    // 상황 안내 메시지가 필요 없는 Spring MVC 예외(404, 405, 415).
    // 모두 Spring의 ErrorResponse를 구현하므로 상태 코드와 헤더(405의 Allow 등)를 그대로 쓴다.
    @ExceptionHandler({
            NoResourceFoundException.class,
            NoHandlerFoundException.class,
            HttpRequestMethodNotSupportedException.class,
            HttpMediaTypeNotSupportedException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleSpringMvcException(Exception e) {
        org.springframework.web.ErrorResponse errorResponse = (org.springframework.web.ErrorResponse) e;
        log.warn("{}: {}", e.getClass().getSimpleName(), e.getMessage());

        ErrorCode errorCode = ErrorCode.from(errorResponse.getStatusCode());
        return ResponseEntity.status(errorResponse.getStatusCode())
                .headers(errorResponse.getHeaders())
                .body(ApiResponse.fail(errorCode));
    }

    // 위 핸들러가 처리하지 않은 예외.
    // - Spring Security 예외는 다시 던져 security 핸들러(401/403)가 처리하게 한다. (메서드 보안 대비)
    // - Spring의 ErrorResponse를 구현한 예외(목록에 없는 Spring MVC 예외, ResponseStatusException 등)는 그 상태 코드를 유지한다.
    // - 그 외는 500으로 응답하고, 원인 메시지는 응답에 노출하지 않고 로그로만 남긴다.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception e) throws Exception {
        if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
            throw e;
        }

        if (e instanceof org.springframework.web.ErrorResponse errorResponse) {
            ErrorCode errorCode = ErrorCode.from(errorResponse.getStatusCode());
            if (errorCode.getStatus().is5xxServerError()) {
                log.error("{}: {}", e.getClass().getSimpleName(), e.getMessage(), e);
            } else {
                log.warn("{}: {}", e.getClass().getSimpleName(), e.getMessage());
            }
            return ResponseEntity.status(errorResponse.getStatusCode())
                    .headers(errorResponse.getHeaders())
                    .body(ApiResponse.fail(errorCode));
        }

        log.error("Unhandled exception", e);
        ErrorCode errorCode = ErrorCode.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(errorCode.getStatus())
                .body(ApiResponse.fail(errorCode));
    }
}

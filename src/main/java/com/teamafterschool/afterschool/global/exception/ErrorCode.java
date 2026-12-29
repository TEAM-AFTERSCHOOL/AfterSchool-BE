package com.teamafterschool.afterschool.global.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    // common
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "잘못된 요청입니다."),
    MISSING_REQUIRED_FIELD(HttpStatus.BAD_REQUEST, "필수 입력 항목이 누락되었습니다."),
    INVALID_FILTER(HttpStatus.BAD_REQUEST, "잘못된 필터 값입니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 HTTP 메서드입니다."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 Content-Type입니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),

    // auth
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "인증이 필요합니다."),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "만료된 토큰입니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "학번, 이름 또는 비밀번호가 올바르지 않습니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 계정입니다."),
    INVALID_EMAIL_FORMAT(HttpStatus.BAD_REQUEST, "이메일 형식이 올바르지 않습니다."),
    EMAIL_DOMAIN_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "허용되지 않은 이메일 도메인입니다."),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    EMAIL_SEND_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "메일 발송에 실패했습니다. 다시 시도해 주세요."),
    INVALID_VERIFICATION_CODE(HttpStatus.BAD_REQUEST, "인증번호가 일치하지 않습니다."),
    VERIFICATION_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "인증번호 유효시간이 만료되었습니다."),
    VERIFICATION_ATTEMPTS_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "인증번호 입력 횟수를 초과했습니다."),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "이메일 인증이 완료되지 않았습니다."),
    PASSWORD_POLICY_VIOLATION(HttpStatus.BAD_REQUEST, "비밀번호가 정책을 충족하지 않습니다."),
    PASSWORD_CONFIRM_MISMATCH(HttpStatus.BAD_REQUEST, "비밀번호와 비밀번호 확인이 일치하지 않습니다."),
    SAME_AS_OLD_PASSWORD(HttpStatus.BAD_REQUEST, "기존 비밀번호와 같은 비밀번호입니다."),
    INVALID_ROLE_CODE(HttpStatus.BAD_REQUEST, "존재하지 않는 권한 코드입니다."),
    ROLE_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "만료된 권한 코드입니다."),
    ALREADY_INITIALIZED(HttpStatus.CONFLICT, "이미 초기 설정을 마친 계정입니다."),

    // student
    INVALID_FILE_TYPE(HttpStatus.BAD_REQUEST, "엑셀 파일이 아닙니다."),
    INVALID_FILE_FORMAT(HttpStatus.BAD_REQUEST, "파일 양식이 올바르지 않습니다."),
    INVALID_ROWS(HttpStatus.BAD_REQUEST, "잘못된 행이 있습니다."),

    // application period
    INVALID_PERIOD(HttpStatus.BAD_REQUEST, "종료 일시가 시작 일시보다 빠릅니다."),
    PERIOD_NOT_SET(HttpStatus.NOT_FOUND, "수강 신청 기간이 설정되지 않았습니다."),
    PERIOD_NOT_OPEN(HttpStatus.CONFLICT, "진행 중인 기간이 아닙니다."),
    NOT_APPLICATION_PERIOD(HttpStatus.BAD_REQUEST, "수강 신청 기간이 아닙니다."),

    // course
    COURSE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 강좌입니다."),
    NOT_COURSE_OWNER(HttpStatus.FORBIDDEN, "본인 담당 강좌가 아닙니다."),
    TEACHER_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 담당 교직원입니다."),
    INVALID_FEE(HttpStatus.BAD_REQUEST, "허용되지 않는 수강비입니다."),
    INVALID_CAPACITY(HttpStatus.BAD_REQUEST, "최대 정원 또는 대기 인원이 올바르지 않습니다."),
    DUPLICATE_COURSE(HttpStatus.CONFLICT, "이미 등록된 강좌입니다."),
    CAPACITY_BELOW_ENROLLED(HttpStatus.CONFLICT, "최대 정원을 현재 신청 인원보다 적게 설정할 수 없습니다."),
    COURSE_ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 승인 또는 반려된 강좌입니다."),
    REJECT_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "반려 사유를 입력해야 합니다."),
    INVALID_STATUS(HttpStatus.BAD_REQUEST, "허용되지 않는 상태 값입니다."),
    COURSE_NOT_APPROVED(HttpStatus.CONFLICT, "승인되지 않은 강좌입니다."),
    COURSE_DETAIL_UNAVAILABLE(HttpStatus.FORBIDDEN, "수강 신청 기간에는 강좌 상세를 조회할 수 없습니다."),
    NOT_PRE_SELECTED_COURSE(HttpStatus.BAD_REQUEST, "기선발 강좌가 아닙니다."),
    APPLICATION_ALREADY_OPEN(HttpStatus.BAD_REQUEST, "수강 신청이 이미 열려 등록할 수 없습니다."),
    CAPACITY_EXCEEDED(HttpStatus.CONFLICT, "등록 인원이 최대 정원을 초과합니다."),

    // application
    GRADE_NOT_ALLOWED(HttpStatus.FORBIDDEN, "수강 대상 학년이 아닙니다."),
    COURSE_FULL(HttpStatus.CONFLICT, "정원과 대기 인원이 모두 찼습니다."),
    ALREADY_APPLIED(HttpStatus.CONFLICT, "이미 신청한 강좌입니다."),
    APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "신청 내역이 없습니다."),

    // survey
    SURVEY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 설문입니다."),
    SURVEY_ALREADY_PUBLISHED(HttpStatus.CONFLICT, "이미 게시된 설문입니다."),
    SURVEY_ALREADY_SUBMITTED(HttpStatus.CONFLICT, "이미 제출한 설문입니다."),
    INVALID_PUBLISH_DATE(HttpStatus.BAD_REQUEST, "게시일이 현재보다 과거입니다."),
    INVALID_QUESTION_TYPE(HttpStatus.BAD_REQUEST, "허용되지 않는 답변 유형입니다."),
    CHOICE_OPTIONS_REQUIRED(HttpStatus.BAD_REQUEST, "선택형 질문에는 선택지가 필요합니다."),
    REQUIRED_ANSWER_MISSING(HttpStatus.BAD_REQUEST, "필수 질문에 답하지 않았습니다."),
    INVALID_ANSWER(HttpStatus.BAD_REQUEST, "질문 형식에 맞지 않는 답입니다."),
    NOT_ENROLLED(HttpStatus.FORBIDDEN, "수강하지 않는 강좌의 설문입니다."),

    // fee
    INVALID_BUDGET(HttpStatus.BAD_REQUEST, "예산이 올바르지 않습니다."),
    COURSE_NOT_FINISHED(HttpStatus.BAD_REQUEST, "모든 시수가 끝나지 않은 강좌입니다."),

    // audit log
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "시작 날짜가 종료 날짜보다 늦습니다.");

    private final HttpStatus status;
    private final String message;

    /**
     * Spring MVC 예외의 상태 코드에 맞는 ErrorCode.
     * 대응하는 항목이 없으면 5xx는 INTERNAL_SERVER_ERROR, 그 외는 INVALID_INPUT.
     */
    public static ErrorCode from(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> AUTHENTICATION_REQUIRED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            default -> status.is5xxServerError() ? INTERNAL_SERVER_ERROR : INVALID_INPUT;
        };
    }
}

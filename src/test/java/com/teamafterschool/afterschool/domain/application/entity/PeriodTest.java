package com.teamafterschool.afterschool.domain.application.entity;

import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PeriodTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 3, 4, 18, 0, 0);

    @Test
    void 시작과_종료_일시가_유효하면_생성할_수_있다() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);

        assertThat(period.getType()).isEqualTo(PeriodType.APPLICATION);
        assertThat(period.getStartAt()).isEqualTo(START);
        assertThat(period.getEndAt()).isEqualTo(END);
    }

    @Test
    void 같은_날짜여도_종료_시각이_시작_시각보다_늦으면_생성할_수_있다() {
        LocalDateTime sameDayEnd = LocalDateTime.of(2026, 3, 2, 18, 0, 0);

        Period period = Period.of(PeriodType.SURVEY, START, sameDayEnd);

        assertThat(period.getStartAt()).isEqualTo(START);
        assertThat(period.getEndAt()).isEqualTo(sameDayEnd);
    }

    @Test
    void 타입이나_시작_또는_종료_일시가_null이면_MISSING_REQUIRED_FIELD() {
        assertErrorCode(() -> Period.of(null, START, END), ErrorCode.MISSING_REQUIRED_FIELD);
        assertErrorCode(() -> Period.of(PeriodType.APPLICATION, null, END), ErrorCode.MISSING_REQUIRED_FIELD);
        assertErrorCode(() -> Period.of(PeriodType.APPLICATION, START, null), ErrorCode.MISSING_REQUIRED_FIELD);
    }

    @Test
    void 종료_일시가_시작_일시보다_빠르거나_같으면_INVALID_PERIOD() {
        assertErrorCode(() -> Period.of(PeriodType.APPLICATION, END, START), ErrorCode.INVALID_PERIOD);
        assertErrorCode(() -> Period.of(PeriodType.APPLICATION, START, START), ErrorCode.INVALID_PERIOD);
    }

    @Test
    void 기간을_수정하면_시작과_종료_일시가_변경된다() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);
        LocalDateTime newStart = START.plusDays(1);
        LocalDateTime newEnd = END.plusDays(1);

        period.update(newStart, newEnd);

        assertThat(period.getStartAt()).isEqualTo(newStart);
        assertThat(period.getEndAt()).isEqualTo(newEnd);
    }

    @Test
    void 수정_시_종료_일시가_시작_일시보다_빠르거나_같으면_INVALID_PERIOD이고_기존_값을_유지한다() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);

        assertErrorCode(() -> period.update(START, START), ErrorCode.INVALID_PERIOD);
        assertErrorCode(() -> period.update(END, START), ErrorCode.INVALID_PERIOD);
        assertThat(period.getStartAt()).isEqualTo(START);
        assertThat(period.getEndAt()).isEqualTo(END);
    }

    @Test
    void 현재_시각에_따라_상태가_BEFORE_OPEN_CLOSED로_판정된다() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);

        assertThat(period.getStatus(START.minusSeconds(1))).isEqualTo(PeriodStatus.BEFORE);
        assertThat(period.getStatus(START)).isEqualTo(PeriodStatus.OPEN);
        assertThat(period.getStatus(END.minusSeconds(1))).isEqualTo(PeriodStatus.OPEN);
        assertThat(period.getStatus(END)).isEqualTo(PeriodStatus.CLOSED);
        assertThat(period.getStatus(END.plusSeconds(1))).isEqualTo(PeriodStatus.CLOSED);
    }

    @Test
    void OPEN_상태에서_close를_호출하면_종료_일시가_현재_시각으로_바뀐다() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);
        LocalDateTime now = LocalDateTime.of(2026, 3, 3, 12, 0, 0);

        period.close(now);

        assertThat(period.getStartAt()).isEqualTo(START);
        assertThat(period.getEndAt()).isEqualTo(now);
        assertThat(period.getStatus(now)).isEqualTo(PeriodStatus.CLOSED);
    }

    @Test
    void BEFORE나_CLOSED_상태에서_close를_호출하면_PERIOD_NOT_OPEN() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);

        assertErrorCode(() -> period.close(START.minusSeconds(1)), ErrorCode.PERIOD_NOT_OPEN);
        assertErrorCode(() -> period.close(END), ErrorCode.PERIOD_NOT_OPEN);
        assertThat(period.getEndAt()).isEqualTo(END);
    }

    @Test
    void 시작_시각과_같은_시각에_close를_호출하면_INVALID_PERIOD() {
        Period period = Period.of(PeriodType.APPLICATION, START, END);

        assertErrorCode(() -> period.close(START), ErrorCode.INVALID_PERIOD);
        assertErrorCode(() -> period.close(START.plusNanos(500_000_000)), ErrorCode.INVALID_PERIOD);
        assertThat(period.getEndAt()).isEqualTo(END);
    }

    @Test
    void 소수_초는_초_단위로_정규화한_뒤_검증하고_저장한다() {
        LocalDateTime startWithNanos = LocalDateTime.of(2026, 3, 2, 9, 0, 0, 100_000_000);
        LocalDateTime endWithNanos = LocalDateTime.of(2026, 3, 2, 9, 0, 0, 900_000_000);

        assertErrorCode(
                () -> Period.of(PeriodType.APPLICATION, startWithNanos, endWithNanos),
                ErrorCode.INVALID_PERIOD
        );

        LocalDateTime validEndWithNanos = LocalDateTime.of(2026, 3, 2, 9, 0, 1, 900_000_000);
        Period period = Period.of(PeriodType.APPLICATION, startWithNanos, validEndWithNanos);
        assertThat(period.getStartAt()).isEqualTo(LocalDateTime.of(2026, 3, 2, 9, 0, 0));
        assertThat(period.getEndAt()).isEqualTo(LocalDateTime.of(2026, 3, 2, 9, 0, 1));
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                        ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}

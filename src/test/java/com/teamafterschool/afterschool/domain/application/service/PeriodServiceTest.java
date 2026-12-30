package com.teamafterschool.afterschool.domain.application.service;

import com.teamafterschool.afterschool.domain.application.dto.OpenPeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodResponse;
import com.teamafterschool.afterschool.domain.application.entity.Period;
import com.teamafterschool.afterschool.domain.application.entity.PeriodStatus;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import com.teamafterschool.afterschool.domain.application.repository.PeriodRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PeriodServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 1, 10, 0, 0);

    @Mock
    private PeriodRepository periodRepository;

    private Clock clock;
    private PeriodService periodService;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        periodService = new PeriodService(periodRepository, clock, TransactionOperations.withoutTransaction());
    }

    // --- 조회 ---

    @ParameterizedTest
    @CsvSource({
            "1, 2, BEFORE",
            "0, 1, OPEN",
            "-1, 0, CLOSED"
    })
    void 기간을_조회하면_현재_시각_기준_상태를_함께_반환한다(int startOffset, int endOffset, PeriodStatus expected) {
        LocalDateTime startAt = NOW.plusDays(startOffset);
        LocalDateTime endAt = NOW.plusDays(endOffset);
        given(periodRepository.findById(PeriodType.SURVEY))
                .willReturn(Optional.of(Period.of(PeriodType.SURVEY, startAt, endAt)));

        PeriodResponse response = periodService.getPeriod(PeriodType.SURVEY);

        assertThat(response).isEqualTo(new PeriodResponse(startAt, endAt, expected));
    }

    @Test
    void 설정된_기간이_없으면_조회는_PERIOD_NOT_SET() {
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());

        assertThatThrownBy(() -> periodService.getPeriod(PeriodType.APPLICATION))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PERIOD_NOT_SET));
    }

    // --- 설정 / 수정 ---

    @Test
    void 기간이_없으면_새로_저장하고_상태를_계산해_반환한다() {
        LocalDateTime startAt = LocalDateTime.of(2026, 3, 2, 9, 0, 0);
        LocalDateTime endAt = LocalDateTime.of(2026, 3, 4, 18, 0, 0);
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());
        given(periodRepository.save(any(Period.class))).willAnswer(invocation -> invocation.getArgument(0));

        PeriodResponse response = periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(startAt, endAt));

        ArgumentCaptor<Period> captor = ArgumentCaptor.forClass(Period.class);
        verify(periodRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo(PeriodType.APPLICATION);
        assertThat(response).isEqualTo(new PeriodResponse(startAt, endAt, PeriodStatus.BEFORE));
    }

    @Test
    void 동시_최초_저장으로_PK_충돌이_나면_재조회해_덮어쓴다() {
        LocalDateTime startAt = NOW.plusDays(1);
        LocalDateTime endAt = NOW.plusDays(2);
        Period winner = Period.of(PeriodType.APPLICATION, NOW.plusDays(3), NOW.plusDays(4));
        given(periodRepository.findById(PeriodType.APPLICATION))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(winner));
        given(periodRepository.save(any(Period.class)))
                .willThrow(new DataIntegrityViolationException("duplicate key"));

        PeriodResponse response = periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(startAt, endAt));

        assertThat(winner.getStartAt()).isEqualTo(startAt);
        assertThat(winner.getEndAt()).isEqualTo(endAt);
        assertThat(response).isEqualTo(new PeriodResponse(startAt, endAt, PeriodStatus.BEFORE));
    }

    @Test
    void 이미_설정된_기간이_있으면_새로_저장하지_않고_덮어쓴다() {
        Period existing = Period.of(
                PeriodType.SURVEY,
                LocalDateTime.of(2026, 2, 20, 9, 0, 0),
                LocalDateTime.of(2026, 2, 25, 18, 0, 0)
        );
        LocalDateTime newStart = LocalDateTime.of(2026, 3, 1, 9, 0, 0);
        LocalDateTime newEnd = LocalDateTime.of(2026, 3, 5, 18, 0, 0);
        given(periodRepository.findById(PeriodType.SURVEY)).willReturn(Optional.of(existing));

        PeriodResponse response = periodService.setPeriod(PeriodType.SURVEY, new PeriodRequest(newStart, newEnd));

        verify(periodRepository, never()).save(any());
        assertThat(existing.getStartAt()).isEqualTo(newStart);
        assertThat(existing.getEndAt()).isEqualTo(newEnd);
        assertThat(response).isEqualTo(new PeriodResponse(newStart, newEnd, PeriodStatus.OPEN));
    }

    @Test
    void 신청과_설문은_각각의_타입_키로_독립적으로_조회한다() {
        Period app = Period.of(PeriodType.APPLICATION, NOW.plusDays(1), NOW.plusDays(2));
        Period survey = Period.of(PeriodType.SURVEY, NOW.plusDays(3), NOW.plusDays(4));
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.of(app));
        given(periodRepository.findById(PeriodType.SURVEY)).willReturn(Optional.of(survey));

        periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(NOW.plusDays(1), NOW.plusDays(5)));
        periodService.setPeriod(PeriodType.SURVEY, new PeriodRequest(NOW.plusDays(6), NOW.plusDays(7)));

        assertThat(app.getEndAt()).isEqualTo(NOW.plusDays(5));
        assertThat(survey.getStartAt()).isEqualTo(NOW.plusDays(6));
        assertThat(survey.getEndAt()).isEqualTo(NOW.plusDays(7));
    }

    @Test
    void 종료_일시가_시작_일시보다_빠르거나_같으면_INVALID_PERIOD이고_저장하지_않는다() {
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());

        assertErrorCode(
                () -> periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(NOW, NOW.minusMinutes(1))),
                ErrorCode.INVALID_PERIOD
        );
        assertErrorCode(
                () -> periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(NOW, NOW)),
                ErrorCode.INVALID_PERIOD
        );
        verify(periodRepository, never()).save(any());
    }

    @Test
    void 시작이나_종료가_null이면_MISSING_REQUIRED_FIELD() {
        assertErrorCode(
                () -> periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(null, NOW.plusDays(1))),
                ErrorCode.MISSING_REQUIRED_FIELD
        );
        assertErrorCode(
                () -> periodService.setPeriod(PeriodType.APPLICATION, new PeriodRequest(NOW, null)),
                ErrorCode.MISSING_REQUIRED_FIELD
        );
    }

    // --- 지금 열기 ---

    @Test
    void 지금_열기하면_시작_일시는_현재_시각이고_상태는_OPEN이다() {
        LocalDateTime endAt = NOW.plusDays(2);
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());
        given(periodRepository.save(any(Period.class))).willAnswer(invocation -> invocation.getArgument(0));

        PeriodResponse response = periodService.openPeriod(PeriodType.APPLICATION, new OpenPeriodRequest(endAt));

        assertThat(response).isEqualTo(new PeriodResponse(NOW, endAt, PeriodStatus.OPEN));
    }

    @Test
    void 이미_설정된_기간이_있을_때_지금_열기하면_시작_일시를_현재_시각으로_덮어쓴다() {
        Period existing = Period.of(PeriodType.SURVEY, NOW.plusDays(5), NOW.plusDays(6));
        LocalDateTime endAt = NOW.plusDays(1);
        given(periodRepository.findById(PeriodType.SURVEY)).willReturn(Optional.of(existing));

        PeriodResponse response = periodService.openPeriod(PeriodType.SURVEY, new OpenPeriodRequest(endAt));

        verify(periodRepository, never()).save(any());
        assertThat(existing.getStartAt()).isEqualTo(NOW);
        assertThat(existing.getEndAt()).isEqualTo(endAt);
        assertThat(response.status()).isEqualTo(PeriodStatus.OPEN);
    }

    @Test
    void 지금_열기에서_만료일이_null이면_MISSING_REQUIRED_FIELD() {
        assertErrorCode(
                () -> periodService.openPeriod(PeriodType.APPLICATION, new OpenPeriodRequest(null)),
                ErrorCode.MISSING_REQUIRED_FIELD
        );
        verify(periodRepository, never()).save(any());
    }

    @Test
    void 지금_열기에서_만료일이_현재_시각보다_빠르거나_같으면_INVALID_PERIOD() {
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());

        assertErrorCode(
                () -> periodService.openPeriod(PeriodType.APPLICATION, new OpenPeriodRequest(NOW)),
                ErrorCode.INVALID_PERIOD
        );
        assertErrorCode(
                () -> periodService.openPeriod(PeriodType.APPLICATION, new OpenPeriodRequest(NOW.minusSeconds(1))),
                ErrorCode.INVALID_PERIOD
        );
        verify(periodRepository, never()).save(any());
    }

    // --- 지금 닫기 ---

    @Test
    void 열린_상태에서_지금_닫기하면_종료_일시가_현재_시각으로_바뀌고_상태는_CLOSED이다() {
        LocalDateTime startAt = NOW.minusHours(2);
        Period existing = Period.of(PeriodType.APPLICATION, startAt, NOW.plusDays(1));
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.of(existing));

        PeriodResponse response = periodService.closePeriod(PeriodType.APPLICATION);

        assertThat(response).isEqualTo(new PeriodResponse(startAt, NOW, PeriodStatus.CLOSED));
        assertThat(existing.getStartAt()).isEqualTo(startAt);
        assertThat(existing.getEndAt()).isEqualTo(NOW);
    }

    @Test
    void 기간이_설정되지_않은_상태에서_지금_닫기하면_PERIOD_NOT_SET() {
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.empty());

        assertErrorCode(() -> periodService.closePeriod(PeriodType.APPLICATION), ErrorCode.PERIOD_NOT_SET);
    }

    @Test
    void BEFORE_상태에서_지금_닫기하면_PERIOD_NOT_OPEN() {
        Period existing = Period.of(PeriodType.APPLICATION, NOW.plusHours(1), NOW.plusDays(1));
        given(periodRepository.findById(PeriodType.APPLICATION)).willReturn(Optional.of(existing));

        assertErrorCode(() -> periodService.closePeriod(PeriodType.APPLICATION), ErrorCode.PERIOD_NOT_OPEN);
    }

    @Test
    void CLOSED_상태에서_지금_닫기하면_PERIOD_NOT_OPEN() {
        Period existing = Period.of(PeriodType.SURVEY, NOW.minusDays(2), NOW.minusHours(1));
        given(periodRepository.findById(PeriodType.SURVEY)).willReturn(Optional.of(existing));

        assertErrorCode(() -> periodService.closePeriod(PeriodType.SURVEY), ErrorCode.PERIOD_NOT_OPEN);
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                        ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(errorCode);
    }
}

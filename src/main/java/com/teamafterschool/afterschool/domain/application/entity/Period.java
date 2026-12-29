package com.teamafterschool.afterschool.domain.application.entity;

import com.teamafterschool.afterschool.global.common.BaseEntity;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "period")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Period extends BaseEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PeriodType type;

    @Column(nullable = false)
    private LocalDateTime startAt;

    @Column(nullable = false)
    private LocalDateTime endAt;

    private Period(PeriodType type, LocalDateTime startAt, LocalDateTime endAt) {
        this.type = type;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public static Period of(PeriodType type, LocalDateTime startAt, LocalDateTime endAt) {
        if (type == null) {
            throw new BusinessException(ErrorCode.MISSING_REQUIRED_FIELD);
        }
        LocalDateTime normalizedStartAt = truncateToSeconds(startAt);
        LocalDateTime normalizedEndAt = truncateToSeconds(endAt);
        validatePeriod(normalizedStartAt, normalizedEndAt);
        return new Period(type, normalizedStartAt, normalizedEndAt);
    }

    public void update(LocalDateTime startAt, LocalDateTime endAt) {
        LocalDateTime normalizedStartAt = truncateToSeconds(startAt);
        LocalDateTime normalizedEndAt = truncateToSeconds(endAt);
        validatePeriod(normalizedStartAt, normalizedEndAt);
        this.startAt = normalizedStartAt;
        this.endAt = normalizedEndAt;
    }

    public void close(LocalDateTime now) {
        LocalDateTime normalizedNow = truncateToSeconds(now);
        if (getStatus(normalizedNow) != PeriodStatus.OPEN) {
            throw new BusinessException(ErrorCode.PERIOD_NOT_OPEN);
        }
        validatePeriod(startAt, normalizedNow);
        this.endAt = normalizedNow;
    }

    public PeriodStatus getStatus(LocalDateTime now) {
        LocalDateTime normalizedNow = truncateToSeconds(now);
        if (normalizedNow.isBefore(startAt)) {
            return PeriodStatus.BEFORE;
        }
        if (normalizedNow.isBefore(endAt)) {
            return PeriodStatus.OPEN;
        }
        return PeriodStatus.CLOSED;
    }

    private static LocalDateTime truncateToSeconds(LocalDateTime value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.SECONDS);
    }

    private static void validatePeriod(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt == null || endAt == null) {
            throw new BusinessException(ErrorCode.MISSING_REQUIRED_FIELD);
        }
        if (!endAt.isAfter(startAt)) {
            throw new BusinessException(ErrorCode.INVALID_PERIOD);
        }
    }
}

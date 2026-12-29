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
        validatePeriod(startAt, endAt);
        return new Period(type, startAt, endAt);
    }

    public void update(LocalDateTime startAt, LocalDateTime endAt) {
        validatePeriod(startAt, endAt);
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public void close(LocalDateTime now) {
        if (getStatus(now) != PeriodStatus.OPEN) {
            throw new BusinessException(ErrorCode.PERIOD_NOT_OPEN);
        }
        this.endAt = now;
    }

    public PeriodStatus getStatus(LocalDateTime now) {
        if (now.isBefore(startAt)) {
            return PeriodStatus.BEFORE;
        }
        if (now.isBefore(endAt)) {
            return PeriodStatus.OPEN;
        }
        return PeriodStatus.CLOSED;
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

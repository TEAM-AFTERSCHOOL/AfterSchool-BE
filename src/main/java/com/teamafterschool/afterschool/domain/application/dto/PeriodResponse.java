package com.teamafterschool.afterschool.domain.application.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.teamafterschool.afterschool.domain.application.entity.Period;
import com.teamafterschool.afterschool.domain.application.entity.PeriodStatus;
import java.time.LocalDateTime;

public record PeriodResponse(
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime startAt,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime endAt,
        PeriodStatus status
) {

    public static PeriodResponse of(Period period, LocalDateTime now) {
        return new PeriodResponse(
                period.getStartAt(),
                period.getEndAt(),
                period.getStatus(now)
        );
    }
}

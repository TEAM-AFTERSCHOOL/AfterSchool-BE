package com.teamafterschool.afterschool.domain.application.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record PeriodRequest(
        @NotNull
        LocalDateTime startAt,
        @NotNull
        LocalDateTime endAt
) {
}

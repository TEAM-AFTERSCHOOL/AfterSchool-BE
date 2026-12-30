package com.teamafterschool.afterschool.domain.application.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public record OpenPeriodRequest(
        @NotNull
        LocalDateTime endAt
) {
}

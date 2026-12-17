package com.teamafterschool.afterschool.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record StudentLoginRequest(
        @NotBlank
        String studentNumber,
        @NotBlank
        String name,
        @NotBlank
        String password
) {
}

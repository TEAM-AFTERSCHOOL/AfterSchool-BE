package com.teamafterschool.afterschool.domain.auth.dto;

public record StudentLoginRequest(
        String studentNumber,
        String name,
        String password
) {
}

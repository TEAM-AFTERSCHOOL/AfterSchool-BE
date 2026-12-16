package com.teamafterschool.afterschool.domain.auth.dto;

public record TeacherLoginRequest(
        String email,
        String password
) {
}

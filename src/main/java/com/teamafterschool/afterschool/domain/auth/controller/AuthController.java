package com.teamafterschool.afterschool.domain.auth.controller;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResponse;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.dto.TeacherLoginRequest;
import com.teamafterschool.afterschool.domain.auth.service.AuthService;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/student/login")
    public ResponseEntity<ApiResponse<LoginResponse>> loginStudent(@RequestBody StudentLoginRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.loginStudent(request)));
    }

    @PostMapping("/teacher/login")
    public ResponseEntity<ApiResponse<LoginResponse>> loginTeacher(@RequestBody TeacherLoginRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.loginTeacher(request)));
    }
}

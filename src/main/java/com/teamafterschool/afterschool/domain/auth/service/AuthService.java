package com.teamafterschool.afterschool.domain.auth.service;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResponse;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.dto.TeacherLoginRequest;
import com.teamafterschool.afterschool.domain.auth.repository.RefreshTokenRepository;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import com.teamafterschool.afterschool.domain.user.entity.TeacherEntity;
import com.teamafterschool.afterschool.domain.user.repository.StudentRepository;
import com.teamafterschool.afterschool.domain.user.repository.TeacherRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;

    public LoginResponse loginStudent(StudentLoginRequest request) {
        if (request.studentNumber() == null || request.password() == null) {
            throw invalidCredentials();
        }
        StudentEntity student = studentRepository.findByStudentNumber(request.studentNumber()).orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), student.getPassword())){
            throw invalidCredentials();
        }
//                .filter(s -> passwordEncoder.matches(request.password(), s.getPassword()))
//                .orElseThrow(AuthService::invalidCredentials);

        return issueTokens(student.getId(), Role.STUDENT, !student.isInitialized());
    }

    public LoginResponse loginTeacher(TeacherLoginRequest request) {
        if (request.email() == null || request.password() == null) {
            throw invalidCredentials();
        }
        TeacherEntity teacher = teacherRepository.findByEmail(request.email())
                .orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), teacher.getPassword())) {
            throw invalidCredentials();
        }

        return issueTokens(teacher.getId(), teacher.getRole(), false);
    }

    private LoginResponse issueTokens(Long userId, Role role, boolean initialSetupRequired) {
        String accessToken = jwtProvider.createAccessToken(userId, role);
        String refreshToken = jwtProvider.createRefreshToken(userId);
        refreshTokenRepository.save(role, userId, refreshToken);
        return new LoginResponse(accessToken, refreshToken, initialSetupRequired);
    }

    // 아이디 존재 여부가 드러나지 않도록 아이디 없음과 비밀번호 불일치를 같은 에러로 응답한다.
    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }
}

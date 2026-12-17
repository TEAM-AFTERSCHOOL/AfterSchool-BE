package com.teamafterschool.afterschool.domain.auth.service;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.repository.RefreshTokenRepository;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import com.teamafterschool.afterschool.domain.user.repository.StudentRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final PasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder(4);
    private static final String RAW_PASSWORD = "password123";
    private static final String ENCODED_PASSWORD = PASSWORD_ENCODER.encode(RAW_PASSWORD);
    private static final String NAME = "홍길동";

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtProvider jwtProvider;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(studentRepository, refreshTokenRepository,
                PASSWORD_ENCODER, jwtProvider);
    }

    // --- 학생 ---

    @Test
    void 학생은_학번과_비밀번호로_로그인하고_리프레시_토큰이_STUDENT_키로_저장된다() {
        StudentEntity student = student(1L, true);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));
        given(jwtProvider.createAccessToken(1L, Role.STUDENT)).willReturn("access");
        given(jwtProvider.createRefreshToken(1L)).willReturn("refresh");

        LoginResult result = authService.loginStudent(new StudentLoginRequest("2202", NAME, RAW_PASSWORD));

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.accessToken()).isEqualTo("access");
        assertThat(result.refreshToken()).isEqualTo("refresh");
        assertThat(result.initialSetupRequired()).isFalse();
        verify(refreshTokenRepository).save(Role.STUDENT, 1L, "refresh");
    }

    @Test
    void 초기_설정_전_학생은_initialSetupRequired가_true다() {
        StudentEntity student = student(1L, false);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        LoginResult result = authService.loginStudent(new StudentLoginRequest("2202", NAME, RAW_PASSWORD));

        assertThat(result.initialSetupRequired()).isTrue();
    }

    @Test
    void 없는_학번이면_INVALID_CREDENTIALS() {
        given(studentRepository.findByStudentNumber("9999")).willReturn(Optional.empty());

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("9999", NAME, RAW_PASSWORD)));
    }

    @Test
    void 학생_비밀번호가_틀리면_INVALID_CREDENTIALS() {
        StudentEntity student = mock(StudentEntity.class);
        given(student.getPassword()).willReturn(ENCODED_PASSWORD);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", NAME, "wrong")));
    }

    @Test
    void 학번이나_이름이나_비밀번호가_비어_있으면_INVALID_CREDENTIALS() {
        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest(null, NAME, RAW_PASSWORD)));
        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", null, RAW_PASSWORD)));
        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", NAME, null)));
    }

    private void assertInvalidCredentials(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        verify(refreshTokenRepository, never()).save(any(), any(), any());
    }

    private static StudentEntity student(Long id, boolean initialized) {
        StudentEntity student = mock(StudentEntity.class);
        given(student.getId()).willReturn(id);
        given(student.getPassword()).willReturn(ENCODED_PASSWORD);
        given(student.isInitialized()).willReturn(initialized);
        return student;
    }
}

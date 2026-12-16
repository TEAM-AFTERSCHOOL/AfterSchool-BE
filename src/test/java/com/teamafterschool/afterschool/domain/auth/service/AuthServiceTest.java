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

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private TeacherRepository teacherRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtProvider jwtProvider;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(studentRepository, teacherRepository, refreshTokenRepository,
                PASSWORD_ENCODER, jwtProvider);
    }

    // --- 학생 ---

    @Test
    void 학생은_학번과_비밀번호로_로그인하고_리프레시_토큰이_STUDENT_키로_저장된다() {
        StudentEntity student = student(1L, true);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));
        given(jwtProvider.createAccessToken(1L, Role.STUDENT)).willReturn("access");
        given(jwtProvider.createRefreshToken(1L)).willReturn("refresh");

        LoginResponse response = authService.loginStudent(new StudentLoginRequest("2202", RAW_PASSWORD));

        assertThat(response.accessToken()).isEqualTo("access");
        assertThat(response.refreshToken()).isEqualTo("refresh");
        assertThat(response.initialSetupRequired()).isFalse();
        verify(refreshTokenRepository).save(Role.STUDENT, 1L, "refresh");
    }

    @Test
    void 초기_설정_전_학생은_initialSetupRequired가_true다() {
        StudentEntity student = student(1L, false);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        LoginResponse response = authService.loginStudent(new StudentLoginRequest("2202", RAW_PASSWORD));

        assertThat(response.initialSetupRequired()).isTrue();
    }

    @Test
    void 없는_학번이면_INVALID_CREDENTIALS() {
        given(studentRepository.findByStudentNumber("9999")).willReturn(Optional.empty());

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("9999", RAW_PASSWORD)));
    }

    @Test
    void 학생_비밀번호가_틀리면_INVALID_CREDENTIALS() {
        StudentEntity student = mock(StudentEntity.class);
        given(student.getPassword()).willReturn(ENCODED_PASSWORD);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", "wrong")));
    }

    @Test
    void 학번이나_비밀번호가_비어_있으면_INVALID_CREDENTIALS() {
        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest(null, RAW_PASSWORD)));
        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", null)));
    }

    // --- 교직원 ---

    @Test
    void 교직원은_이메일과_비밀번호로_로그인하고_리프레시_토큰이_TEACHER_키로_저장된다() {
        TeacherEntity teacher = teacher(1L, Role.TEACHER);
        given(teacherRepository.findByEmail("teacher@dsm.hs.kr")).willReturn(Optional.of(teacher));
        given(jwtProvider.createAccessToken(1L, Role.TEACHER)).willReturn("access");
        given(jwtProvider.createRefreshToken(1L)).willReturn("refresh");

        LoginResponse response = authService.loginTeacher(new TeacherLoginRequest("teacher@dsm.hs.kr", RAW_PASSWORD));

        assertThat(response.accessToken()).isEqualTo("access");
        assertThat(response.initialSetupRequired()).isFalse();
        verify(refreshTokenRepository).save(Role.TEACHER, 1L, "refresh");
    }

    @Test
    void 어드민은_ADMIN_역할로_토큰을_받고_ADMIN_키로_저장된다() {
        TeacherEntity admin = teacher(2L, Role.ADMIN);
        given(teacherRepository.findByEmail("admin@dsm.hs.kr")).willReturn(Optional.of(admin));
        given(jwtProvider.createRefreshToken(2L)).willReturn("refresh");

        authService.loginTeacher(new TeacherLoginRequest("admin@dsm.hs.kr", RAW_PASSWORD));

        verify(jwtProvider).createAccessToken(2L, Role.ADMIN);
        verify(refreshTokenRepository).save(Role.ADMIN, 2L, "refresh");
    }

    @Test
    void 없는_이메일이면_INVALID_CREDENTIALS() {
        given(teacherRepository.findByEmail("none@dsm.hs.kr")).willReturn(Optional.empty());

        assertInvalidCredentials(() -> authService.loginTeacher(new TeacherLoginRequest("none@dsm.hs.kr", RAW_PASSWORD)));
    }

    @Test
    void 교직원_비밀번호가_틀리면_INVALID_CREDENTIALS() {
        TeacherEntity teacher = mock(TeacherEntity.class);
        given(teacher.getPassword()).willReturn(ENCODED_PASSWORD);
        given(teacherRepository.findByEmail("teacher@dsm.hs.kr")).willReturn(Optional.of(teacher));

        assertInvalidCredentials(() -> authService.loginTeacher(new TeacherLoginRequest("teacher@dsm.hs.kr", "wrong")));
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

    private static TeacherEntity teacher(Long id, Role role) {
        TeacherEntity teacher = mock(TeacherEntity.class);
        given(teacher.getId()).willReturn(id);
        given(teacher.getPassword()).willReturn(ENCODED_PASSWORD);
        given(teacher.getRole()).willReturn(role);
        return teacher;
    }
}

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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    // 테스트 속도를 위해 cost 4를 쓴다. 더미 해시도 같은 인코더로 만들어지므로 cost가 같아야 한다.
    private static final int BCRYPT_COST = 4;
    private static final String RAW_PASSWORD = "password123";
    private static final String ENCODED_PASSWORD = new BCryptPasswordEncoder(BCRYPT_COST).encode(RAW_PASSWORD);
    private static final String NAME = "홍길동";

    @Mock
    private StudentRepository studentRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtProvider jwtProvider;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = spy(new BCryptPasswordEncoder(BCRYPT_COST));
        authService = new AuthService(studentRepository, refreshTokenRepository,
                passwordEncoder, jwtProvider);
    }

    // --- 학생 ---

    @Test
    void 학생은_학번과_이름과_비밀번호로_로그인하고_리프레시_토큰이_STUDENT_키로_저장된다() {
        StudentEntity student = student(1L, true);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));
        given(jwtProvider.createAccessToken(1L, Role.STUDENT)).willReturn("access");
        given(jwtProvider.createRefreshToken(1L, Role.STUDENT)).willReturn("refresh");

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
        given(student.getName()).willReturn(NAME);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", NAME, "wrong")));
    }

    @Test
    void 이름이_저장된_이름과_다르면_INVALID_CREDENTIALS() {
        StudentEntity student = mock(StudentEntity.class);
        given(student.getPassword()).willReturn(ENCODED_PASSWORD);
        given(student.getName()).willReturn(NAME);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", "김철수", RAW_PASSWORD)));
    }

    // --- 타이밍 공격 방어: 어느 실패 경로든 BCrypt 비교를 한 번 수행한다 ---

    @Test
    void 없는_학번이어도_같은_cost의_BCrypt_해시로_비밀번호_비교를_수행한다() {
        given(studentRepository.findByStudentNumber("9999")).willReturn(Optional.empty());

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("9999", NAME, RAW_PASSWORD)));

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder).matches(eq(RAW_PASSWORD), hash.capture());
        // 형식이 잘못된 해시는 BCrypt가 계산 없이 false를 반환하므로, 올바른 형식과 같은 cost인지 확인한다.
        assertThat(hash.getValue()).matches("^\\$2[aby]?\\$0" + BCRYPT_COST + "\\$.{53}$");
    }

    @Test
    void 이름이_달라도_비밀번호_비교를_수행한다() {
        StudentEntity student = mock(StudentEntity.class);
        given(student.getPassword()).willReturn(ENCODED_PASSWORD);
        given(student.getName()).willReturn(NAME);
        given(studentRepository.findByStudentNumber("2202")).willReturn(Optional.of(student));

        assertInvalidCredentials(() -> authService.loginStudent(new StudentLoginRequest("2202", "김철수", RAW_PASSWORD)));

        verify(passwordEncoder).matches(RAW_PASSWORD, ENCODED_PASSWORD);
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
        given(student.getName()).willReturn(NAME);
        given(student.isInitialized()).willReturn(initialized);
        return student;
    }
}

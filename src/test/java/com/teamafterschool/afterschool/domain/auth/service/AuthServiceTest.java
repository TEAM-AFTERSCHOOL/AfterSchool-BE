package com.teamafterschool.afterschool.domain.auth.service;

import com.teamafterschool.afterschool.domain.auth.dto.LoginResult;
import com.teamafterschool.afterschool.domain.auth.dto.ReissueResult;
import com.teamafterschool.afterschool.domain.auth.exception.TokenReissueException;
import com.teamafterschool.afterschool.domain.auth.dto.StudentLoginRequest;
import com.teamafterschool.afterschool.domain.auth.repository.RefreshTokenRepository;
import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import com.teamafterschool.afterschool.domain.user.repository.StudentRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.AccessTokenBlacklist;
import com.teamafterschool.afterschool.global.security.AuthUser;
import com.teamafterschool.afterschool.global.security.jwt.AccessTokenClaims;
import com.teamafterschool.afterschool.global.security.jwt.JwtAuthenticationException;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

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
    @Mock
    private AccessTokenBlacklist accessTokenBlacklist;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = spy(new BCryptPasswordEncoder(BCRYPT_COST));
        authService = new AuthService(studentRepository, refreshTokenRepository,
                passwordEncoder, jwtProvider, accessTokenBlacklist);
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

    // --- 로그아웃 (학생·교직원·어드민 공통) ---

    private static final Instant ACCESS_EXPIRES_AT = Instant.parse("2026-12-18T00:30:00Z");
    private static final AccessTokenClaims STUDENT_CLAIMS =
            new AccessTokenClaims(new AuthUser(1L, Role.STUDENT), "jti-1", ACCESS_EXPIRES_AT);

    @Test
    void 로그아웃하면_액세스_토큰을_만료_시각까지_블랙리스트에_올린다() {
        authService.logout(STUDENT_CLAIMS, "refresh");

        verify(accessTokenBlacklist).add("jti-1", ACCESS_EXPIRES_AT);
    }

    @Test
    void 필터가_검증한_내용을_그대로_쓰고_토큰을_다시_파싱하지_않는다() {
        authService.logout(STUDENT_CLAIMS, "refresh");

        verifyNoInteractions(jwtProvider);
    }

    @Test
    void 리프레시_토큰을_먼저_지운_뒤_블랙리스트에_올린다() {
        authService.logout(STUDENT_CLAIMS, "refresh");

        InOrder inOrder = inOrder(refreshTokenRepository, accessTokenBlacklist);
        inOrder.verify(refreshTokenRepository).deleteIfMatches(Role.STUDENT, 1L, "refresh");
        inOrder.verify(accessTokenBlacklist).add("jti-1", ACCESS_EXPIRES_AT);
    }

    @Test
    void 리프레시_토큰_삭제가_실패하면_블랙리스트에_올리지_않아_로그아웃을_재시도할_수_있다() {
        willThrow(new RedisConnectionFailureException("down"))
                .given(refreshTokenRepository).deleteIfMatches(Role.STUDENT, 1L, "refresh");

        assertThatThrownBy(() -> authService.logout(STUDENT_CLAIMS, "refresh"))
                .isInstanceOf(RedisConnectionFailureException.class);

        verify(accessTokenBlacklist, never()).add(any(), any());
    }

    @Test
    void 리프레시_토큰_쿠키가_있으면_저장된_토큰과_같을_때만_삭제한다() {
        authService.logout(STUDENT_CLAIMS, "refresh");

        verify(refreshTokenRepository).deleteIfMatches(Role.STUDENT, 1L, "refresh");
        verify(refreshTokenRepository, never()).delete(any(), any());
    }

    @Test
    void 리프레시_토큰_쿠키가_없으면_사용자의_리프레시_토큰을_삭제한다() {
        authService.logout(STUDENT_CLAIMS, null);

        verify(refreshTokenRepository).delete(Role.STUDENT, 1L);
        verify(refreshTokenRepository, never()).deleteIfMatches(any(), any(), any());
    }

    @Test
    void 교직원도_같은_방식으로_로그아웃되며_교직원_키의_토큰을_지운다() {
        AccessTokenClaims teacher = new AccessTokenClaims(new AuthUser(7L, Role.TEACHER), "jti-7", ACCESS_EXPIRES_AT);

        authService.logout(teacher, "refresh");

        verify(accessTokenBlacklist).add("jti-7", ACCESS_EXPIRES_AT);
        verify(refreshTokenRepository).deleteIfMatches(Role.TEACHER, 7L, "refresh");
    }

    // --- 토큰 재발급 (학생·교직원·어드민 공통) ---

    @Test
    void 재발급하면_새_액세스_토큰과_리프레시_토큰을_발급하고_저장된_리프레시_토큰을_교체한다() {
        given(jwtProvider.parseRefreshToken("old-refresh")).willReturn(new AuthUser(1L, Role.STUDENT));
        given(jwtProvider.createAccessToken(1L, Role.STUDENT)).willReturn("new-access");
        given(jwtProvider.createRefreshToken(1L, Role.STUDENT)).willReturn("new-refresh");
        given(refreshTokenRepository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh")).willReturn(true);

        ReissueResult result = authService.reissue("old-refresh");

        assertThat(result.accessToken()).isEqualTo("new-access");
        assertThat(result.refreshToken()).isEqualTo("new-refresh");
        verify(refreshTokenRepository).replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh");
    }

    @Test
    void 교직원은_교직원_키의_리프레시_토큰을_교체한다() {
        given(jwtProvider.parseRefreshToken("old-refresh")).willReturn(new AuthUser(7L, Role.TEACHER));
        given(jwtProvider.createAccessToken(7L, Role.TEACHER)).willReturn("new-access");
        given(jwtProvider.createRefreshToken(7L, Role.TEACHER)).willReturn("new-refresh");
        given(refreshTokenRepository.replaceIfMatches(Role.TEACHER, 7L, "old-refresh", "new-refresh")).willReturn(true);

        authService.reissue("old-refresh");

        verify(refreshTokenRepository).replaceIfMatches(Role.TEACHER, 7L, "old-refresh", "new-refresh");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void 리프레시_토큰_쿠키가_없으면_AUTHENTICATION_REQUIRED(String refreshToken) {
        assertReissueFails(() -> authService.reissue(refreshToken), ErrorCode.AUTHENTICATION_REQUIRED);

        verifyNoInteractions(jwtProvider, refreshTokenRepository);
    }

    @ParameterizedTest
    @EnumSource(value = ErrorCode.class, names = {"TOKEN_EXPIRED", "INVALID_TOKEN"})
    void 리프레시_토큰_검증에_실패하면_같은_에러코드로_실패하고_저장소를_건드리지_않는다(ErrorCode errorCode) {
        given(jwtProvider.parseRefreshToken("bad-refresh")).willThrow(new JwtAuthenticationException(errorCode));

        assertReissueFails(() -> authService.reissue("bad-refresh"), errorCode);

        verifyNoInteractions(refreshTokenRepository);
    }

    // 세션은 사용자당 1개다. 저장된 토큰과 다르면 다른 기기에서 다시 로그인했거나, 이미 로그아웃했거나,
    // 이미 교체된 토큰이므로 요청한 쪽만 다시 로그인하게 하고 저장된 세션은 건드리지 않는다.
    @Test
    void 저장된_리프레시_토큰과_다르면_INVALID_TOKEN이고_저장된_세션은_지우지_않는다() {
        given(jwtProvider.parseRefreshToken("old-refresh")).willReturn(new AuthUser(1L, Role.STUDENT));
        given(jwtProvider.createRefreshToken(1L, Role.STUDENT)).willReturn("new-refresh");
        given(refreshTokenRepository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh")).willReturn(false);

        assertReissueFails(() -> authService.reissue("old-refresh"), ErrorCode.INVALID_TOKEN);

        verify(refreshTokenRepository, never()).delete(any(), any());
        verify(refreshTokenRepository, never()).deleteIfMatches(any(), any(), any());
    }

    // Redis 장애는 재로그인이 필요한 상황이 아니므로 TokenReissueException(쿠키 삭제)으로 바꾸지 않는다.
    @Test
    void Redis_장애는_그대로_전파되어_쿠키를_지우지_않는다() {
        given(jwtProvider.parseRefreshToken("old-refresh")).willReturn(new AuthUser(1L, Role.STUDENT));
        given(refreshTokenRepository.replaceIfMatches(any(), anyLong(), anyString(), any()))
                .willThrow(new RedisConnectionFailureException("down"));

        assertThatThrownBy(() -> authService.reissue("old-refresh"))
                .isInstanceOf(RedisConnectionFailureException.class);
    }

    private static void assertReissueFails(org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
                                           ErrorCode errorCode) {
        assertThatThrownBy(call)
                .isInstanceOf(TokenReissueException.class)
                .extracting(e -> ((TokenReissueException) e).getErrorCode())
                .isEqualTo(errorCode);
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

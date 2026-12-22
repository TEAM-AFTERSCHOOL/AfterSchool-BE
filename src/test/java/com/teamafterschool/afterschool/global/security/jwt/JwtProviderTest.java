package com.teamafterschool.afterschool.global.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.AuthUser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import org.junit.jupiter.api.Test;

class JwtProviderTest {

    private static final String SECRET = "test-secret-key-must-be-at-least-256-bits-long-0123456789";
    private static final String OTHER_SECRET = "other-secret-key-must-be-at-least-256-bits-long-987654321";
    private static final Instant NOW = Instant.parse("2026-12-14T00:00:00Z");
    private static final String SID = "sid-1";

    private final JwtProperties properties =
            new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(14));
    private final JwtProvider jwtProvider = providerAt(properties, NOW);

    @Test
    void 액세스_토큰에서_사용자_ID와_역할을_꺼낼_수_있다() {
        String token = jwtProvider.createAccessToken(1L, Role.TEACHER, SID);

        AuthUser authUser = jwtProvider.parseAccessToken(token);

        assertThat(authUser.userId()).isEqualTo(1L);
        assertThat(authUser.role()).isEqualTo(Role.TEACHER);
    }

    @Test
    void 액세스_토큰에는_블랙리스트_키로_쓸_세션_ID가_들어_있다() {
        AccessTokenClaims claims = jwtProvider.parseAccessTokenClaims(jwtProvider.createAccessToken(1L, Role.STUDENT, SID));

        assertThat(claims.authUser()).isEqualTo(new AuthUser(1L, Role.STUDENT));
        assertThat(claims.sessionId()).isEqualTo(SID);
    }

    // 1초 안에 같은 세션으로 두 번 발급해도 토큰 문자열이 같아지지 않도록 jti를 넣는다.
    @Test
    void 같은_사용자와_세션과_시각이어도_액세스_토큰이_다르다() {
        String first = jwtProvider.createAccessToken(1L, Role.STUDENT, SID);
        String second = jwtProvider.createAccessToken(1L, Role.STUDENT, SID);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void 세션_ID가_없는_액세스_토큰은_로그아웃으로_막을_수_없으므로_INVALID_TOKEN으로_거부된다() {
        String token = signedToken("access", "STUDENT", null);

        assertThatThrownBy(() -> jwtProvider.parseAccessTokenClaims(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 만료된_액세스_토큰은_TOKEN_EXPIRED으로_거부된다() {
        String token = jwtProvider.createAccessToken(1L, Role.STUDENT, SID);
        JwtProvider later = providerAt(properties, NOW.plus(Duration.ofMinutes(31)));

        assertThatThrownBy(() -> later.parseAccessToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.TOKEN_EXPIRED);
    }

    @Test
    void 만료_직전의_액세스_토큰은_통과한다() {
        String token = jwtProvider.createAccessToken(1L, Role.STUDENT, SID);
        JwtProvider later = providerAt(properties, NOW.plus(Duration.ofMinutes(29)));

        assertThat(later.parseAccessToken(token).userId()).isEqualTo(1L);
    }

    @Test
    void 다른_키로_서명된_토큰은_INVALID_TOKEN으로_거부된다() {
        JwtProvider other = providerAt(
                new JwtProperties(OTHER_SECRET, Duration.ofMinutes(30), Duration.ofDays(14)), NOW);
        String token = other.createAccessToken(1L, Role.ADMIN, SID);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 형식이_잘못된_토큰은_INVALID_TOKEN으로_거부된다() {
        assertThatThrownBy(() -> jwtProvider.parseAccessToken("not-a-jwt"))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 리프레시_토큰은_액세스_토큰으로_쓸_수_없다() {
        String refreshToken = jwtProvider.createRefreshToken(1L, Role.STUDENT, SID);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(refreshToken))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 리프레시_토큰에서_사용자_ID와_역할을_꺼낼_수_있다() {
        String refreshToken = jwtProvider.createRefreshToken(7L, Role.TEACHER, SID);

        RefreshTokenClaims claims = jwtProvider.parseRefreshToken(refreshToken);

        assertThat(claims.authUser()).isEqualTo(new AuthUser(7L, Role.TEACHER));
        assertThat(claims.sessionId()).isEqualTo(SID);
    }

    // 1초 안에 재발급하면 jti가 없을 때 이전 토큰과 같은 문자열이 되어, 교체해도 이전 토큰이 계속 유효해진다.
    @Test
    void 같은_세션으로_같은_시각에_재발급해도_리프레시_토큰이_다르다() {
        String first = jwtProvider.createRefreshToken(1L, Role.STUDENT, SID);
        String second = jwtProvider.createRefreshToken(1L, Role.STUDENT, SID);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void 세션_ID가_없는_리프레시_토큰은_INVALID_TOKEN으로_거부된다() {
        String token = signedToken("refresh", "STUDENT", null);

        assertThatThrownBy(() -> jwtProvider.parseRefreshToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 같은_ID와_시각이어도_역할이_다르면_리프레시_토큰이_다르다() {
        String studentToken = jwtProvider.createRefreshToken(1L, Role.STUDENT, SID);
        String teacherToken = jwtProvider.createRefreshToken(1L, Role.TEACHER, SID);

        assertThat(studentToken).isNotEqualTo(teacherToken);
    }

    @Test
    void role_클레임이_없는_리프레시_토큰은_INVALID_TOKEN으로_거부된다() {
        String token = signedToken("refresh", null, SID);

        assertThatThrownBy(() -> jwtProvider.parseRefreshToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 알_수_없는_role의_리프레시_토큰은_INVALID_TOKEN으로_거부된다() {
        String token = signedToken("refresh", "SUPERUSER", SID);

        assertThatThrownBy(() -> jwtProvider.parseRefreshToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 액세스_토큰은_리프레시_토큰으로_쓸_수_없다() {
        String accessToken = jwtProvider.createAccessToken(7L, Role.STUDENT, SID);

        assertThatThrownBy(() -> jwtProvider.parseRefreshToken(accessToken))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 시크릿이_256비트보다_짧으면_생성할_수_없다() {
        JwtProperties weak = new JwtProperties("short", Duration.ofMinutes(30), Duration.ofDays(14));

        assertThatThrownBy(() -> providerAt(weak, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void role_클레임이_없는_액세스_토큰은_INVALID_TOKEN으로_거부된다() {
        String token = signedAccessToken(null);

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void 알_수_없는_role의_액세스_토큰은_INVALID_TOKEN으로_거부된다() {
        String token = signedAccessToken("SUPERUSER");

        assertThatThrownBy(() -> jwtProvider.parseAccessToken(token))
                .isInstanceOf(JwtAuthenticationException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    /** 올바른 키로 서명했지만 role 클레임만 조작한 액세스 토큰. */
    private static String signedAccessToken(String role) {
        return signedToken("access", role, SID);
    }

    /** 올바른 키로 서명했지만 role, sid 클레임을 조작한 토큰. null이면 클레임을 넣지 않는다. */
    private static String signedToken(String type, String role, String sessionId) {
        var builder = Jwts.builder()
                .subject("1")
                .claim("type", type)
                .id("jti")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(Duration.ofMinutes(30))));
        if (role != null) {
            builder.claim("role", role);
        }
        if (sessionId != null) {
            builder.claim("sid", sessionId);
        }
        return builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static JwtProvider providerAt(JwtProperties properties, Instant instant) {
        return new JwtProvider(properties, Clock.fixed(instant, ZoneOffset.UTC));
    }
}

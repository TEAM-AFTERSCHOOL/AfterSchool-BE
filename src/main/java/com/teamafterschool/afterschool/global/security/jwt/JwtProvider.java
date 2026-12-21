package com.teamafterschool.afterschool.global.security.jwt;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import com.teamafterschool.afterschool.global.security.AuthUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtProvider {

    private static final int MIN_SECRET_BYTES = 32; // HS256 최소 256비트
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_TYPE = "type";
    private static final String CLAIM_SESSION_ID = "sid";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final JwtProperties properties;
    private final Clock clock;
    private final SecretKey key;
    private final JwtParser parser;

    public JwtProvider(JwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.key = createKey(properties.secret());
        this.parser = Jwts.parser()
                .verifyWith(key)
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    public String createAccessToken(Long userId, Role role, String sessionId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_ROLE, role.name())
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .claim(CLAIM_SESSION_ID, sessionId)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.accessTokenValidity())))
                .signWith(key)
                .compact();
    }

    public String createRefreshToken(Long userId, Role role, String sessionId) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_ROLE, role.name())
                .claim(CLAIM_TYPE, TYPE_REFRESH)
                .claim(CLAIM_SESSION_ID, sessionId)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.refreshTokenValidity())))
                .signWith(key)
                .compact();
    }

    public AuthUser parseAccessToken(String token) {
        return parseAccessTokenClaims(token).authUser();
    }

    // sid가 없는 액세스 토큰은 로그아웃해도 블랙리스트로 막을 수 없으므로 거부한다.
    public AccessTokenClaims parseAccessTokenClaims(String token) {
        Claims claims = parse(token, TYPE_ACCESS);
        return new AccessTokenClaims(toAuthUser(claims), sessionId(claims));
    }

    // role이 없는 리프레시 토큰은 어느 계정(학생/교직원)의 것인지 확인할 수 없으므로 거부한다.
    // sid가 없으면 재발급한 토큰이 세션을 이어받을 수 없으므로 거부한다.
    public RefreshTokenClaims parseRefreshToken(String token) {
        Claims claims = parse(token, TYPE_REFRESH);
        return new RefreshTokenClaims(toAuthUser(claims), sessionId(claims));
    }

    private static String sessionId(Claims claims) {
        String sessionId;
        try {
            sessionId = claims.get(CLAIM_SESSION_ID, String.class);
        } catch (JwtException e) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN, e);
        }
        if (sessionId == null || sessionId.isBlank()) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN);
        }
        return sessionId;
    }

    private static AuthUser toAuthUser(Claims claims) {
        try {
            String role = claims.get(CLAIM_ROLE, String.class);
            if (role == null) {
                throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN);
            }
            return new AuthUser(Long.parseLong(claims.getSubject()), Role.valueOf(role));
        } catch (IllegalArgumentException | JwtException e) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN, e);
        }
    }

    private Claims parse(String token, String expectedType) {
        Claims claims;
        try {
            claims = parser.parseSignedClaims(token).getPayload();
        } catch (ExpiredJwtException e) {
            throw new JwtAuthenticationException(ErrorCode.TOKEN_EXPIRED, e);
        } catch (JwtException | IllegalArgumentException e) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN, e);
        }
        if (!expectedType.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new JwtAuthenticationException(ErrorCode.INVALID_TOKEN);
        }
        return claims;
    }

    private static SecretKey createKey(String secret) {
        if (secret == null) {
            throw new IllegalArgumentException("jwt.secret이 설정되지 않았습니다.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("jwt.secret은 256비트(32바이트) 이상이어야 합니다.");
        }
        return Keys.hmacShaKeyFor(bytes);
    }
}

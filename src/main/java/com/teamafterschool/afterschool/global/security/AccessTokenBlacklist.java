package com.teamafterschool.afterschool.global.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 로그아웃한 액세스 토큰의 jti를 Redis에 보관해, 만료 전이라도 다시 쓰지 못하게 한다.
 * 토큰이 만료되면 어차피 거부되므로 남은 유효시간만큼만 보관한다. (blacklist:access:{jti})
 * 인증 필터가 매 요청 조회하므로 domain이 아닌 global/security에 둔다.
 */
@Component
@RequiredArgsConstructor
public class AccessTokenBlacklist {

    private static final String KEY_PREFIX = "blacklist:access:";
    private static final String VALUE = "1";

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    public void add(String tokenId, Instant expiresAt) {
        Duration remaining = Duration.between(clock.instant(), expiresAt);
        if (remaining.isNegative() || remaining.isZero()) {
            return;
        }
        redisTemplate.opsForValue().set(key(tokenId), VALUE, remaining);
    }

    public boolean contains(String tokenId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key(tokenId)));
    }

    private static String key(String tokenId) {
        return KEY_PREFIX + tokenId;
    }
}

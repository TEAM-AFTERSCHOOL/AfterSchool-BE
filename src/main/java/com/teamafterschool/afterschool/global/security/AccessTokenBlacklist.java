package com.teamafterschool.afterschool.global.security;

import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 로그아웃한 세션의 sid를 Redis에 보관해, 그 세션의 액세스 토큰을 만료 전이라도 다시 쓰지 못하게 한다. (blacklist:session:{sid})
 * 로그아웃과 경합한 재발급이 같은 세션으로 새 액세스 토큰을 만들 수 있고, 그 토큰은 요청에 실린 토큰보다 늦게 만료되므로
 * 남은 시간이 아니라 액세스 토큰 유효시간 전체만큼 보관한다. 새로 로그인하면 sid가 바뀌므로 새 세션에는 영향이 없다.
 * 인증 필터가 매 요청 조회하므로 domain이 아닌 global/security에 둔다.
 */
@Component
@RequiredArgsConstructor
public class AccessTokenBlacklist {

    private static final String KEY_PREFIX = "blacklist:session:";
    private static final String VALUE = "1";

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;

    public void add(String sessionId) {
        redisTemplate.opsForValue().set(key(sessionId), VALUE, jwtProperties.accessTokenValidity());
    }

    public boolean contains(String sessionId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key(sessionId)));
    }

    private static String key(String sessionId) {
        return KEY_PREFIX + sessionId;
    }
}

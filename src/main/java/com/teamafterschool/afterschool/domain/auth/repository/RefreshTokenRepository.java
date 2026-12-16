package com.teamafterschool.afterschool.domain.auth.repository;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * 리프레시 토큰을 Redis에 저장한다.
 * 학생과 교직원은 테이블이 달라 id가 겹칠 수 있으므로 키에 역할을 넣는다. (refresh:STUDENT:1, refresh:TEACHER:1, refresh:ADMIN:2)
 * 역할은 바뀌지 않는다는 전제다. 역할 변경 기능이 생기면 키 규칙도 다시 정해야 한다.
 */
@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    private static final String KEY_PREFIX = "refresh:";

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;

    public void save(Role role, Long userId, String refreshToken) {
        redisTemplate.opsForValue().set(key(role, userId), refreshToken, jwtProperties.refreshTokenValidity());
    }

    static String key(Role role, Long userId) {
        return KEY_PREFIX + role.name() + ":" + userId;
    }
}

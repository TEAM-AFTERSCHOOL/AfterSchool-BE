package com.teamafterschool.afterschool.domain.auth.repository;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

/**
 * 리프레시 토큰을 Redis에 저장한다.
 * 학생과 교직원은 테이블이 달라 id가 겹칠 수 있으므로 키에 역할을 넣는다. (refresh:STUDENT:1, refresh:TEACHER:1, refresh:ADMIN:2)
 * 세션은 사용자당 1개다. 새로 로그인하면 이전 기기의 리프레시 토큰은 덮어써져 무효가 된다.
 * 역할은 바뀌지 않는다는 전제다. 역할 변경 기능이 생기면 키 규칙도 다시 정해야 한다.
 */
@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    private static final String KEY_PREFIX = "refresh:";

    // 비교와 삭제 사이에 새 로그인이 끼어들어 새 세션이 지워지지 않도록 Redis 안에서 한 번에 실행한다.
    private static final RedisScript<Long> DELETE_IF_MATCHES = RedisScript.of(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);

    // 재발급 요청이 동시에 와도 한 요청만 교체에 성공하도록 비교와 교체를 Redis 안에서 한 번에 실행한다.
    private static final RedisScript<Long> REPLACE_IF_MATCHES = RedisScript.of(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then "
                    + "redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3]) return 1 "
                    + "else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;

    public void save(Role role, Long userId, String refreshToken) {
        redisTemplate.opsForValue().set(key(role, userId), refreshToken, jwtProperties.refreshTokenValidity());
    }

    /** 저장된 토큰이 주어진 토큰과 같을 때만 삭제한다. 다르면 다른 기기에서 새로 로그인한 세션이므로 남긴다. */
    public void deleteIfMatches(Role role, Long userId, String refreshToken) {
        redisTemplate.execute(DELETE_IF_MATCHES, List.of(key(role, userId)), refreshToken);
    }

    /**
     * 저장된 토큰이 주어진 토큰과 같을 때만 새 토큰으로 바꾸고 만료시간을 다시 설정한다.
     * 저장된 토큰이 없거나 다르면 바꾸지 않고 false를 반환한다.
     */
    public boolean replaceIfMatches(Role role, Long userId, String refreshToken, String newRefreshToken) {
        Long result = redisTemplate.execute(REPLACE_IF_MATCHES, List.of(key(role, userId)),
                refreshToken, newRefreshToken, String.valueOf(jwtProperties.refreshTokenValidity().toMillis()));
        return result != null && result == 1L;
    }

    public void delete(Role role, Long userId) {
        redisTemplate.delete(key(role, userId));
    }

    static String key(Role role, Long userId) {
        return KEY_PREFIX + role.name() + ":" + userId;
    }
}

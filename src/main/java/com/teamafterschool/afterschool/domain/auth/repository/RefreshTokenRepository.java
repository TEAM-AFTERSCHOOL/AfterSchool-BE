package com.teamafterschool.afterschool.domain.auth.repository;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

/**
 * 리프레시 토큰을 Redis 해시(sid, token)로 저장한다.
 * 학생과 교직원은 테이블이 달라 id가 겹칠 수 있으므로 키에 역할을 넣는다. (refresh:STUDENT:1, refresh:TEACHER:1, refresh:ADMIN:2)
 * 세션은 사용자당 1개다. 새로 로그인하면 이전 기기의 세션은 덮어써져 무효가 된다.
 * sid는 로그인할 때 정해져 재발급(토큰 교체)해도 바뀌지 않는다. 재발급은 토큰 값으로, 로그아웃은 sid로 비교한다.
 * 그래서 로그아웃은 같은 세션에서 로테이션된 토큰까지 끝내고, 다른 기기의 새 로그인(sid가 다름)은 남긴다.
 * 역할은 바뀌지 않는다는 전제다. 역할 변경 기능이 생기면 키 규칙도 다시 정해야 한다.
 */
@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    private static final String KEY_PREFIX = "refresh:";

    // 이전 세션(또는 배포 전 형식의 문자열 값)을 지우고, 새 세션과 만료시간을 한 번에 저장한다.
    private static final RedisScript<Long> SAVE = RedisScript.of(
            "redis.call('DEL', KEYS[1]) "
                    + "redis.call('HSET', KEYS[1], 'sid', ARGV[1], 'token', ARGV[2]) "
                    + "redis.call('PEXPIRE', KEYS[1], ARGV[3]) return 1",
            Long.class);

    // 재발급 요청이 동시에 와도 한 요청만 교체에 성공하도록 비교와 교체를 Redis 안에서 한 번에 실행한다. sid는 그대로 둔다.
    private static final RedisScript<Long> REPLACE_IF_MATCHES = RedisScript.of(
            "if redis.call('TYPE', KEYS[1]).ok == 'hash' and redis.call('HGET', KEYS[1], 'token') == ARGV[1] then "
                    + "redis.call('HSET', KEYS[1], 'token', ARGV[2]) "
                    + "redis.call('PEXPIRE', KEYS[1], ARGV[3]) return 1 "
                    + "else return 0 end",
            Long.class);

    // 비교와 삭제 사이에 새 로그인이 끼어들어 새 세션이 지워지지 않도록 Redis 안에서 한 번에 실행한다.
    private static final RedisScript<Long> DELETE_IF_SESSION_MATCHES = RedisScript.of(
            "if redis.call('TYPE', KEYS[1]).ok == 'hash' and redis.call('HGET', KEYS[1], 'sid') == ARGV[1] then "
                    + "return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final JwtProperties jwtProperties;

    public void save(Role role, Long userId, String sessionId, String refreshToken) {
        redisTemplate.execute(SAVE, List.of(key(role, userId)), sessionId, refreshToken, ttlMillis());
    }

    /**
     * 저장된 토큰이 주어진 토큰과 같을 때만 새 토큰으로 바꾸고 만료시간을 다시 설정한다.
     * 저장된 토큰이 없거나 다르면 바꾸지 않고 false를 반환한다.
     */
    public boolean replaceIfMatches(Role role, Long userId, String refreshToken, String newRefreshToken) {
        Long result = redisTemplate.execute(REPLACE_IF_MATCHES, List.of(key(role, userId)),
                refreshToken, newRefreshToken, ttlMillis());
        return result != null && result == 1L;
    }

    /** 저장된 세션의 sid가 주어진 sid와 같을 때만 삭제한다. 다르면 다른 기기에서 새로 로그인한 세션이므로 남긴다. */
    public void deleteIfSessionMatches(Role role, Long userId, String sessionId) {
        redisTemplate.execute(DELETE_IF_SESSION_MATCHES, List.of(key(role, userId)), sessionId);
    }

    private String ttlMillis() {
        return String.valueOf(jwtProperties.refreshTokenValidity().toMillis());
    }

    static String key(Role role, Long userId) {
        return KEY_PREFIX + role.name() + ":" + userId;
    }
}

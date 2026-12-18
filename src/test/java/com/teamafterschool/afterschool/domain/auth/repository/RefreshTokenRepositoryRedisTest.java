package com.teamafterschool.afterschool.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 비교 후 삭제는 Lua 스크립트로 Redis 안에서 실행되므로 모킹으로는 검증할 수 없어 실제 Redis로 확인한다.
 * 로컬에 Redis가 없으면 CI 결과로 확인한다. (AGENTS.md)
 */
@DataRedisTest
class RefreshTokenRepositoryRedisTest {

    private static final String KEY = "refresh:STUDENT:1";

    @Autowired
    StringRedisTemplate redisTemplate;

    private RefreshTokenRepository repository;

    @BeforeEach
    void setUp() {
        repository = new RefreshTokenRepository(redisTemplate,
                new JwtProperties("secret", Duration.ofMinutes(30), Duration.ofDays(14)));
        redisTemplate.delete(KEY);
    }

    @Test
    void 저장된_토큰과_같으면_삭제한다() {
        repository.save(Role.STUDENT, 1L, "refresh");

        repository.deleteIfMatches(Role.STUDENT, 1L, "refresh");

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    @Test
    void 저장된_토큰과_다르면_다른_기기의_세션이므로_삭제하지_않는다() {
        repository.save(Role.STUDENT, 1L, "new-device-refresh");

        repository.deleteIfMatches(Role.STUDENT, 1L, "old-device-refresh");

        assertThat(redisTemplate.opsForValue().get(KEY)).isEqualTo("new-device-refresh");
    }

    @Test
    void 저장된_토큰이_없어도_예외_없이_넘어간다() {
        repository.deleteIfMatches(Role.STUDENT, 1L, "refresh");

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    @Test
    void 사용자의_리프레시_토큰을_삭제한다() {
        repository.save(Role.STUDENT, 1L, "refresh");

        repository.delete(Role.STUDENT, 1L);

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }
}

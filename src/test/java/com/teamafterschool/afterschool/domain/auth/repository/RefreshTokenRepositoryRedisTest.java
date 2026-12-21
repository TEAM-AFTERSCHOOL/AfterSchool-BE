package com.teamafterschool.afterschool.domain.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.test.autoconfigure.DataRedisTest;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 저장, 비교 후 삭제, 비교 후 교체는 Lua 스크립트로 Redis 안에서 실행되므로 모킹으로는 검증할 수 없어 실제 Redis로 확인한다.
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

    // --- 저장 ---

    @Test
    void 세션_ID와_리프레시_토큰을_만료시간과_함께_저장한다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "refresh");

        assertThat(storedSessionId()).isEqualTo("sid-1");
        assertThat(storedToken()).isEqualTo("refresh");
        assertThat(redisTemplate.getExpire(KEY, TimeUnit.SECONDS))
                .isGreaterThan(Duration.ofDays(14).minusMinutes(1).toSeconds());
    }

    @Test
    void 새로_로그인하면_이전_세션을_덮어쓴다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "old-device-refresh");

        repository.save(Role.STUDENT, 1L, "sid-2", "new-device-refresh");

        assertThat(storedSessionId()).isEqualTo("sid-2");
        assertThat(storedToken()).isEqualTo("new-device-refresh");
    }

    // 배포 전 형식(문자열 값)의 키가 남아 있어도 로그인이 실패하지 않아야 한다.
    @Test
    void 이전_형식의_값이_남아_있어도_저장할_수_있다() {
        redisTemplate.opsForValue().set(KEY, "legacy-refresh");

        repository.save(Role.STUDENT, 1L, "sid-1", "refresh");

        assertThat(storedToken()).isEqualTo("refresh");
    }

    // --- 로그아웃: 세션 ID로 삭제 ---

    @Test
    void 세션_ID가_같으면_삭제한다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "refresh");

        repository.deleteIfSessionMatches(Role.STUDENT, 1L, "sid-1");

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    // 리뷰 지적 1: 같은 세션의 재발급이 로그아웃보다 먼저 반영되어 토큰 값이 바뀌어도 로그아웃이 세션을 끝낸다.
    @Test
    void 같은_세션에서_재발급으로_토큰이_바뀌었어도_세션_ID가_같으면_삭제한다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "refresh-1");
        repository.replaceIfMatches(Role.STUDENT, 1L, "refresh-1", "refresh-2");

        repository.deleteIfSessionMatches(Role.STUDENT, 1L, "sid-1");

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    @Test
    void 세션_ID가_다르면_다른_기기의_새_세션이므로_삭제하지_않는다() {
        repository.save(Role.STUDENT, 1L, "sid-2", "new-device-refresh");

        repository.deleteIfSessionMatches(Role.STUDENT, 1L, "sid-1");

        assertThat(storedSessionId()).isEqualTo("sid-2");
        assertThat(storedToken()).isEqualTo("new-device-refresh");
    }

    @Test
    void 저장된_세션이_없어도_예외_없이_넘어간다() {
        repository.deleteIfSessionMatches(Role.STUDENT, 1L, "sid-1");

        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    // --- 재발급: 토큰 값으로 교체 ---

    @Test
    void 저장된_토큰과_같으면_새_토큰으로_교체하고_세션_ID는_유지하며_만료시간을_다시_설정한다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "old-refresh");
        redisTemplate.expire(KEY, Duration.ofMinutes(1));

        boolean replaced = repository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh");

        assertThat(replaced).isTrue();
        assertThat(storedToken()).isEqualTo("new-refresh");
        assertThat(storedSessionId()).isEqualTo("sid-1");
        assertThat(redisTemplate.getExpire(KEY, TimeUnit.SECONDS))
                .isGreaterThan(Duration.ofDays(14).minusMinutes(1).toSeconds());
    }

    @Test
    void 저장된_토큰과_다르면_교체하지_않는다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "current-refresh");

        boolean replaced = repository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh");

        assertThat(replaced).isFalse();
        assertThat(storedToken()).isEqualTo("current-refresh");
    }

    @Test
    void 저장된_토큰이_없으면_교체하지_않고_새로_저장하지도_않는다() {
        boolean replaced = repository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh");

        assertThat(replaced).isFalse();
        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    @Test
    void 로그아웃으로_세션이_지워진_뒤에는_교체하지_않는다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "refresh");
        repository.deleteIfSessionMatches(Role.STUDENT, 1L, "sid-1");

        boolean replaced = repository.replaceIfMatches(Role.STUDENT, 1L, "refresh", "new-refresh");

        assertThat(replaced).isFalse();
        assertThat(redisTemplate.hasKey(KEY)).isFalse();
    }

    @Test
    void 같은_토큰으로_두_번_교체하면_두_번째는_실패한다() {
        repository.save(Role.STUDENT, 1L, "sid-1", "old-refresh");

        boolean first = repository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh-1");
        boolean second = repository.replaceIfMatches(Role.STUDENT, 1L, "old-refresh", "new-refresh-2");

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(storedToken()).isEqualTo("new-refresh-1");
    }

    private String storedSessionId() {
        return (String) redisTemplate.opsForHash().get(KEY, "sid");
    }

    private String storedToken() {
        return (String) redisTemplate.opsForHash().get(KEY, "token");
    }
}

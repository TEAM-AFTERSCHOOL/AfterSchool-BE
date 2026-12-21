package com.teamafterschool.afterschool.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AccessTokenBlacklistTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> ops;
    private AccessTokenBlacklist blacklist;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(ops);
        blacklist = new AccessTokenBlacklist(redisTemplate,
                new JwtProperties("secret", Duration.ofMinutes(30), Duration.ofDays(14)));
    }

    // 로그아웃과 경합한 재발급이 로그아웃 직전에 새 액세스 토큰을 만들 수 있다.
    // 그 토큰은 요청에 실린 토큰보다 늦게 만료되므로, 남은 시간이 아니라 액세스 토큰 유효시간 전체만큼 보관한다.
    @Test
    void 세션_ID를_액세스_토큰_유효시간만큼_블랙리스트에_저장한다() {
        blacklist.add("sid-1");

        verify(ops).set("blacklist:session:sid-1", "1", Duration.ofMinutes(30));
    }

    @Test
    void 저장된_세션_ID는_블랙리스트에_있다고_판단한다() {
        given(redisTemplate.hasKey("blacklist:session:sid-1")).willReturn(true);

        assertThat(blacklist.contains("sid-1")).isTrue();
    }

    @Test
    void 저장되지_않은_세션_ID는_블랙리스트에_없다고_판단한다() {
        given(redisTemplate.hasKey("blacklist:session:sid-2")).willReturn(false);

        assertThat(blacklist.contains("sid-2")).isFalse();
    }
}

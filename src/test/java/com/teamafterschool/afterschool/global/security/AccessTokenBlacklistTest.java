package com.teamafterschool.afterschool.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class AccessTokenBlacklistTest {

    private static final Instant NOW = Instant.parse("2026-12-18T00:00:00Z");

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> ops;
    private AccessTokenBlacklist blacklist;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(ops);
        blacklist = new AccessTokenBlacklist(redisTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void 토큰의_남은_유효시간만큼만_블랙리스트에_저장한다() {
        blacklist.add("jti-1", NOW.plus(Duration.ofMinutes(10)));

        verify(ops).set("blacklist:access:jti-1", "1", Duration.ofMinutes(10));
    }

    @Test
    void 이미_만료된_토큰은_저장하지_않는다() {
        blacklist.add("jti-1", NOW);

        verify(ops, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void 저장된_jti는_블랙리스트에_있다고_판단한다() {
        given(redisTemplate.hasKey("blacklist:access:jti-1")).willReturn(true);

        assertThat(blacklist.contains("jti-1")).isTrue();
    }

    @Test
    void 저장되지_않은_jti는_블랙리스트에_없다고_판단한다() {
        given(redisTemplate.hasKey("blacklist:access:jti-2")).willReturn(false);

        assertThat(blacklist.contains("jti-2")).isFalse();
    }
}

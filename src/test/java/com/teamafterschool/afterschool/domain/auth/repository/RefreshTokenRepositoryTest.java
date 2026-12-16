package com.teamafterschool.afterschool.domain.auth.repository;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RefreshTokenRepositoryTest {

    @Test
    @SuppressWarnings("unchecked")
    void 리프레시_토큰을_사용자_구분이_들어간_키로_만료시간과_함께_저장한다() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        given(redisTemplate.opsForValue()).willReturn(ops);
        JwtProperties properties = new JwtProperties("secret", Duration.ofMinutes(30), Duration.ofDays(14));

        new RefreshTokenRepository(redisTemplate, properties).save(Role.STUDENT, 1L, "refresh");

        verify(ops).set("refresh:STUDENT:1", "refresh", Duration.ofDays(14));
    }

    @Test
    void 같은_id라도_역할이_다르면_키가_다르다() {
        assertThat(RefreshTokenRepository.key(Role.STUDENT, 1L))
                .isNotEqualTo(RefreshTokenRepository.key(Role.TEACHER, 1L));
    }
}

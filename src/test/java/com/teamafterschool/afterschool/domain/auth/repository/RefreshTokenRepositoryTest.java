package com.teamafterschool.afterschool.domain.auth.repository;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshTokenRepositoryTest {

    @Test
    void 키에_역할과_사용자_id가_들어간다() {
        assertThat(RefreshTokenRepository.key(Role.STUDENT, 1L)).isEqualTo("refresh:STUDENT:1");
    }

    @Test
    void 같은_id라도_역할이_다르면_키가_다르다() {
        assertThat(RefreshTokenRepository.key(Role.STUDENT, 1L))
                .isNotEqualTo(RefreshTokenRepository.key(Role.TEACHER, 1L));
    }
}

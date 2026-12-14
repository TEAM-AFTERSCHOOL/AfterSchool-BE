package com.teamafterschool.afterschool.global.security;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** 인증된 사용자. SecurityContext의 principal로 쓴다. */
public record AuthUser(Long userId, Role role) {

    public List<GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}

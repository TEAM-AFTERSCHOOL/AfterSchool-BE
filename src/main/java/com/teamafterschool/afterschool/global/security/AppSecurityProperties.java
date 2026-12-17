package com.teamafterschool.afterschool.global.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.security")
public record AppSecurityProperties(boolean swaggerEnabled, List<String> allowedOrigins, Cookie cookie) {

    public AppSecurityProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        cookie = cookie == null ? Cookie.DEFAULT : cookie;
    }

    /**
     * 토큰 쿠키 속성. 프론트와 API의 도메인이 다를 것을 전제로 Secure, SameSite=None을 기본값으로 둔다. (D-005)
     * domain이 비어 있으면 Domain 속성 없이 API 호스트 전용 쿠키로 발급한다.
     */
    public record Cookie(Boolean secure, String sameSite, String domain) {

        static final Cookie DEFAULT = new Cookie(true, "None", null);

        public Cookie {
            secure = secure == null ? Boolean.TRUE : secure;
            sameSite = sameSite == null || sameSite.isBlank() ? "None" : sameSite;
            domain = domain == null || domain.isBlank() ? null : domain;
        }
    }
}

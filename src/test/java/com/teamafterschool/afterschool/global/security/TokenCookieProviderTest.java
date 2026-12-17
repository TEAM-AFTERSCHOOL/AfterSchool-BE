package com.teamafterschool.afterschool.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

class TokenCookieProviderTest {

    private static final JwtProperties JWT_PROPERTIES =
            new JwtProperties("secret", Duration.ofMinutes(30), Duration.ofDays(14));

    @Test
    void 액세스_토큰_쿠키는_HttpOnly이고_모든_경로로_전송되며_액세스_토큰_만료시간을_따른다() {
        TokenCookieProvider provider = provider(new AppSecurityProperties.Cookie(true, "None", null));

        ResponseCookie cookie = provider.accessToken("access");

        assertThat(cookie.getName()).isEqualTo(TokenCookieProvider.ACCESS_TOKEN);
        assertThat(cookie.getName()).isEqualTo("access_token");
        assertThat(cookie.getValue()).isEqualTo("access");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("None");
        assertThat(cookie.getPath()).isEqualTo("/");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    void 리프레시_토큰_쿠키는_auth_경로로만_전송되며_리프레시_토큰_만료시간을_따른다() {
        TokenCookieProvider provider = provider(new AppSecurityProperties.Cookie(true, "None", null));

        ResponseCookie cookie = provider.refreshToken("refresh");

        assertThat(cookie.getName()).isEqualTo(TokenCookieProvider.REFRESH_TOKEN);
        assertThat(cookie.getName()).isEqualTo("refresh_token");
        assertThat(cookie.getValue()).isEqualTo("refresh");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("None");
        assertThat(cookie.getPath()).isEqualTo("/auth");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(14));
    }

    @Test
    void 설정한_secure와_sameSite와_domain이_쿠키에_반영된다() {
        TokenCookieProvider provider = provider(new AppSecurityProperties.Cookie(false, "Lax", "afterschool.kr"));

        for (ResponseCookie cookie : List.of(provider.accessToken("access"), provider.refreshToken("refresh"))) {
            assertThat(cookie.isSecure()).isFalse();
            assertThat(cookie.getSameSite()).isEqualTo("Lax");
            assertThat(cookie.getDomain()).isEqualTo("afterschool.kr");
        }
    }

    @Test
    void domain을_설정하지_않으면_domain_속성이_없다() {
        TokenCookieProvider provider = provider(new AppSecurityProperties.Cookie(true, "None", null));

        assertThat(provider.accessToken("access").getDomain()).isNull();
        assertThat(provider.refreshToken("refresh").getDomain()).isNull();
    }

    @Test
    void 쿠키_설정이_없으면_Secure와_SameSite_None이_기본값이다() {
        AppSecurityProperties properties = new AppSecurityProperties(false, List.of(), null);
        TokenCookieProvider provider = new TokenCookieProvider(properties, JWT_PROPERTIES);

        ResponseCookie cookie = provider.accessToken("access");

        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("None");
        assertThat(cookie.getDomain()).isNull();
    }

    private static TokenCookieProvider provider(AppSecurityProperties.Cookie cookie) {
        return new TokenCookieProvider(new AppSecurityProperties(false, List.of(), cookie), JWT_PROPERTIES);
    }
}

package com.teamafterschool.afterschool.global.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.teamafterschool.afterschool.global.config.ClockConfig;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** app.security.swagger-enabled=true (dev 프로필) 일 때 Swagger 경로가 열리는지 확인한다. */
@WebMvcTest(
        controllers = SecurityConfigTest.PingController.class,
        properties = {
                "jwt.secret=" + SecurityConfigTest.SECRET,
                "jwt.access-token-validity=30m",
                "jwt.refresh-token-validity=14d",
                "app.security.swagger-enabled=true",
                "app.security.allowed-origins=http://localhost:3000"
        })
@Import({SecurityConfigTest.PingController.class, SecurityConfig.class, JwtProvider.class, ClockConfig.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, TokenCookieProvider.class})
class SwaggerAccessTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AccessTokenBlacklist accessTokenBlacklist;

    @Test
    void swagger가_켜져_있으면_api_docs는_토큰_없이_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/v3/api-docs/ping"))
                .andExpect(status().isOk());
    }
}

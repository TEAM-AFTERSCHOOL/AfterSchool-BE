package com.teamafterschool.afterschool.global.security;

import com.teamafterschool.afterschool.domain.user.entity.Role;
import com.teamafterschool.afterschool.global.security.handler.RestAccessDeniedHandler;
import com.teamafterschool.afterschool.global.security.handler.RestAuthenticationEntryPoint;
import com.teamafterschool.afterschool.global.security.jwt.JwtAuthenticationFilter;
import com.teamafterschool.afterschool.global.security.jwt.JwtProperties;
import com.teamafterschool.afterschool.global.security.jwt.JwtProvider;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties({JwtProperties.class, AppSecurityProperties.class})
@RequiredArgsConstructor
public class SecurityConfig {

    // API 명세서에서 인증이 X인 경로만 나열한다. /api/v1/auth/logout은 인증이 필요하므로 /api/v1/auth/** 와일드카드를 쓰지 않는다.
    private static final String[] PUBLIC_PATHS = {
            "/api/v1/students/login",
            "/api/v1/auth/login",
            "/api/v1/auth/reissue",
            "/api/v1/auth/signup",
            "/api/v1/auth/email/send",
            "/api/v1/auth/email/verify",
            "/api/v1/auth/password/reset"
    };
    public static final String LOGOUT_PATH = "/api/v1/auth/logout";
    private static final String[] SWAGGER_PATHS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    private final AppSecurityProperties securityProperties;
    private final JwtProvider jwtProvider;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final AccessTokenBlacklist accessTokenBlacklist;
    private final JsonMapper jsonMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(PUBLIC_PATHS).permitAll();
                    if (securityProperties.swaggerEnabled()) {
                        auth.requestMatchers(SWAGGER_PATHS).permitAll();
                    }
                    auth.requestMatchers("/api/v1/admin/**").hasRole(Role.ADMIN.name())
                            .requestMatchers("/api/v1/teachers/**").hasAnyRole(Role.TEACHER.name(), Role.ADMIN.name())
                            .anyRequest().authenticated();
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider, accessTokenBlacklist, jsonMapper),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(securityProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}

package com.teamafterschool.afterschool.global.security.jwt;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jwt")
public record JwtProperties(String secret, Duration accessTokenValidity, Duration refreshTokenValidity) {
}

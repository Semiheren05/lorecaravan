package com.semiheren.lorecaravan.account.internal.security;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Security settings.
 *
 * @param jwtSecret    HS256 signing secret, at least 32 bytes (env JWT_SECRET)
 * @param cookieSecure value of the Secure flag on the auth cookies
 */
@Validated
@ConfigurationProperties("lorecaravan.security")
public record LoreSecurityProperties(@NotBlank String jwtSecret, boolean cookieSecure) {
}

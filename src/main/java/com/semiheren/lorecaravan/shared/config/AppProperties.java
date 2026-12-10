package com.semiheren.lorecaravan.shared.config;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Application-wide settings. {@code baseUrl} is used to build absolute links in e-mails. */
@Validated
@ConfigurationProperties("lorecaravan")
public record AppProperties(@NotBlank String baseUrl) {
}

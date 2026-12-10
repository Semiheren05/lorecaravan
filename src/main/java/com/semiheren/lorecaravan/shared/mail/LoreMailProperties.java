package com.semiheren.lorecaravan.shared.mail;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Mail settings: the sender address. */
@Validated
@ConfigurationProperties("lorecaravan.mail")
public record LoreMailProperties(@NotBlank String from) {
}

package com.semiheren.lorecaravan.shared.media;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Media settings. {@code dir} is the root directory of {@link LocalDiskMediaStorage}. */
@Validated
@ConfigurationProperties("lorecaravan.media")
public record MediaProperties(@NotBlank String dir) {
}

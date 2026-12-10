package com.semiheren.lorecaravan.shared.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Enables {@code @Async} (runs on virtual threads) and the shared configuration properties. */
@Configuration(proxyBeanMethods = false)
@EnableAsync
@EnableConfigurationProperties(AppProperties.class)
public class AsyncConfig {
}

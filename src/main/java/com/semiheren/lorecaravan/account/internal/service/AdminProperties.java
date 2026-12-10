package com.semiheren.lorecaravan.account.internal.service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Bootstrap administrators. {@code emails} is a comma-separated list; verified accounts with these addresses
 * receive the ADMIN role.
 */
@ConfigurationProperties("lorecaravan.admin")
public record AdminProperties(String emails) {

    public List<String> emailList() {
        if (emails == null || emails.isBlank()) {
            return List.of();
        }
        return Arrays.stream(emails.split(","))
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
    }
}

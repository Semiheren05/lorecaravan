package com.semiheren.lorecaravan.account.internal.dto;

import java.time.Instant;
import java.util.List;

/** A user in the admin list. {@code self} is true for the signed-in admin (their roles cannot be changed). */
public record AdminUserRow(long id, String username, String email, int reputation, String status,
        List<String> roles, Instant createdAt, boolean self) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}

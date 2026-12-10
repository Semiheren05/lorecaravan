package com.semiheren.lorecaravan.account;

import java.util.Set;

/**
 * The authenticated user as seen by other modules. Also the principal in the Spring Security context.
 *
 * @param id       user id
 * @param username user name
 * @param roles    role names without the {@code ROLE_} prefix (for example {@code USER})
 */
public record CurrentUser(long id, String username, Set<String> roles) {

    public CurrentUser {
        roles = Set.copyOf(roles);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}

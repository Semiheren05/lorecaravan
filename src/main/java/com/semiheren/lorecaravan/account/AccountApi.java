package com.semiheren.lorecaravan.account;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Public API of the account module for use by other modules. */
public interface AccountApi {

    /** Finds an active user by id. */
    Optional<CurrentUser> findActiveUser(long userId);

    /** Finds an active user by user name (case-insensitive). */
    Optional<CurrentUser> findActiveUserByUsername(String username);

    /** User names for the given ids in one query (unknown ids are absent from the result). */
    Map<Long, String> usernamesByIds(Collection<Long> userIds);

    /** Atomically adds {@code delta} (may be negative) to the reputation of the user. Unknown ids are ignored. */
    void adjustReputation(long userId, int delta);
}

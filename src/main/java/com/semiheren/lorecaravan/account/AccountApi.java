package com.semiheren.lorecaravan.account;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Public API of the account module for use by other modules. */
public interface AccountApi {

    /** Finds an active user by id. */
    Optional<CurrentUser> findActiveUser(long userId);

    /** User names for the given ids in one query (unknown ids are absent from the result). */
    Map<Long, String> usernamesByIds(Collection<Long> userIds);
}

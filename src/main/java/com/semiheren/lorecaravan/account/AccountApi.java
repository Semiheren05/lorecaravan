package com.semiheren.lorecaravan.account;

import java.util.Optional;

/** Public API of the account module for use by other modules. */
public interface AccountApi {

    /** Finds an active user by id. */
    Optional<CurrentUser> findActiveUser(long userId);
}

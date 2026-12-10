package com.semiheren.lorecaravan.account.internal.dto;

import com.semiheren.lorecaravan.account.CurrentUser;

/** Outcome of a refresh-token presentation. */
public sealed interface RefreshResult {

    /** The token was rotated; the caller must write the new cookies. */
    record Rotated(AuthSession session) implements RefreshResult {
    }

    /** A just-rotated token was replayed by a parallel request: authenticate this request only, touch no cookies. */
    record Grace(CurrentUser user) implements RefreshResult {
    }

    /** Unknown, expired, reused or otherwise unusable token. */
    record Invalid() implements RefreshResult {
    }
}

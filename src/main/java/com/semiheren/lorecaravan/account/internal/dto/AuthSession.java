package com.semiheren.lorecaravan.account.internal.dto;

import com.semiheren.lorecaravan.account.CurrentUser;

/** Result of a login or token refresh: the identity and both raw tokens. */
public record AuthSession(CurrentUser user, String accessToken, String refreshToken) {
}

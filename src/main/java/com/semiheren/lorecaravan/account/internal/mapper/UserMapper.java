package com.semiheren.lorecaravan.account.internal.mapper;

import java.util.Comparator;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.dto.AccountResponse;
import com.semiheren.lorecaravan.account.internal.dto.PublicProfileResponse;
import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.User;

/** Converts between {@link User} entities and DTOs. Roles must already be loaded. */
@Component
public class UserMapper {

    public User toEntity(String username, String email, String passwordHash) {
        return new User(username, email, passwordHash);
    }

    public CurrentUser toCurrentUser(User user) {
        return new CurrentUser(user.getId(), user.getUsername(),
                user.getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet()));
    }

    public AccountResponse toAccountResponse(User user) {
        return new AccountResponse(user.getUsername(), user.getEmail(),
                user.getRoles().stream().map(Role::getName).sorted(Comparator.naturalOrder()).toList(),
                user.getReputation(), user.isEmailVerified(), user.getCreatedAt());
    }

    public PublicProfileResponse toPublicProfile(User user) {
        return new PublicProfileResponse(user.getUsername(), user.getReputation(), user.getCreatedAt());
    }
}

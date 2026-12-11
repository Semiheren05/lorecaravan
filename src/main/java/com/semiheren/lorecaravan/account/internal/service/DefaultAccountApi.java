package com.semiheren.lorecaravan.account.internal.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

@Service
public class DefaultAccountApi implements AccountApi {

    private final UserRepository userRepository;
    private final UserMapper mapper;

    public DefaultAccountApi(UserRepository userRepository, UserMapper mapper) {
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CurrentUser> findActiveUser(long userId) {
        return userRepository.findWithRolesById(userId)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .map(mapper::toCurrentUser);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CurrentUser> findActiveUserByUsername(String username) {
        if (username == null || username.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findWithRolesByUsername(username)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .map(mapper::toCurrentUser);
    }

    @Override
    @Transactional
    public void adjustReputation(long userId, int delta) {
        if (delta != 0) {
            userRepository.addReputation(userId, delta);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, String> usernamesByIds(Collection<Long> userIds) {
        Map<Long, String> names = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return names;
        }
        userRepository.findAllById(userIds).forEach(user -> names.put(user.getId(), user.getUsername()));
        return names;
    }
}

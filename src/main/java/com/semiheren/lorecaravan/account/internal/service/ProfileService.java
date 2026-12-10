package com.semiheren.lorecaravan.account.internal.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.internal.dto.AccountResponse;
import com.semiheren.lorecaravan.account.internal.dto.PublicProfileResponse;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Reads account data for the private /me page and the public profile page. */
@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final UserMapper mapper;

    public ProfileService(UserRepository userRepository, UserMapper mapper) {
        this.userRepository = userRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(long userId) {
        return userRepository.findWithRolesById(userId)
                .map(mapper::toAccountResponse)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public PublicProfileResponse getPublicProfile(String username) {
        return userRepository.findByUsername(username)
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .map(mapper::toPublicProfile)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}

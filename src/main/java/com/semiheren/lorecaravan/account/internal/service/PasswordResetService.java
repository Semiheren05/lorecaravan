package com.semiheren.lorecaravan.account.internal.service;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.internal.dto.ResetPasswordRequest;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.event.PasswordResetRequested;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.exception.AccountException.Reason;
import com.semiheren.lorecaravan.account.internal.repository.RefreshTokenRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

/** Forgot-password and reset-password flows. */
@Service
public class PasswordResetService {

    public static final Duration RESET_TTL = Duration.ofHours(1);

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final OneTimeTokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    public PasswordResetService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
            OneTimeTokenService tokenService, PasswordEncoder passwordEncoder, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.events = events;
    }

    /** Sends a reset mail if the account exists. Never reveals whether it does. */
    @Transactional
    public void requestReset(String email) {
        userRepository.findByEmail(RegistrationService.normalizeEmail(email))
                .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                .ifPresentOrElse(user -> {
                    String token = tokenService.issue(user.getId(), TokenPurpose.PASSWORD_RESET, RESET_TTL);
                    events.publishEvent(new PasswordResetRequested(user.getEmail(), user.getUsername(), token));
                    log.info("Password reset requested: userId={}", user.getId());
                }, () -> log.info("Password reset requested for an unknown address"));
    }

    @Transactional(readOnly = true)
    public boolean isResetTokenValid(String rawToken) {
        return tokenService.isUsable(rawToken, TokenPurpose.PASSWORD_RESET);
    }

    /** Sets the new password, consumes the token and revokes every refresh token of the user. */
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Long userId = tokenService.consume(request.token(), TokenPurpose.PASSWORD_RESET)
                .orElseThrow(() -> new AccountException(Reason.INVALID_TOKEN));
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new AccountException(Reason.INVALID_TOKEN));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        // Bulk update flushes pending changes first (flushAutomatically), so ordering matters: set the hash before.
        int revoked = refreshTokenRepository.revokeAllByUserId(userId, Instant.now());
        log.info("Password reset completed: userId={}, revokedRefreshTokens={}", userId, revoked);
    }
}

package com.semiheren.lorecaravan.account.internal.service;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.semiheren.lorecaravan.account.internal.dto.RegisterRequest;
import com.semiheren.lorecaravan.account.internal.dto.RegistrationResponse;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.event.EmailVerified;
import com.semiheren.lorecaravan.account.internal.event.RegistrationAttemptedWithExistingEmail;
import com.semiheren.lorecaravan.account.internal.event.UserRegistered;
import com.semiheren.lorecaravan.account.internal.event.VerificationResent;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.exception.AccountException.Reason;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

/** Sign-up and e-mail verification. */
@Service
public class RegistrationService {

    public static final Duration VERIFICATION_TTL = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final OneTimeTokenService tokenService;
    private final UserMapper mapper;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;

    public RegistrationService(UserRepository userRepository, RoleRepository roleRepository,
            PasswordEncoder passwordEncoder, OneTimeTokenService tokenService, UserMapper mapper,
            ApplicationEventPublisher events, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.mapper = mapper;
        this.events = events;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Registers a user. An already registered e-mail address is not reported to the caller: the response is the same
     * as for a successful sign-up and the address owner gets a notice mail instead. Not {@code @Transactional}
     * itself, because a unique-index violation would mark an outer transaction rollback-only.
     */
    public RegistrationResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = normalizeEmail(request.email());
        if (userRepository.existsByUsername(username)) {
            throw new AccountException(Reason.USERNAME_TAKEN);
        }
        // always encode, so the e-mail-taken path costs about as much as a real sign-up
        String passwordHash = passwordEncoder.encode(request.password());
        Optional<User> existing = userRepository.findByEmail(email);
        if (existing.isPresent()) {
            notifyExistingOwner(existing.get());
            return new RegistrationResponse(email);
        }
        try {
            transactionTemplate.executeWithoutResult(status -> createUser(username, email, passwordHash));
        } catch (DataIntegrityViolationException e) {
            String message = String.valueOf(e.getMostSpecificCause().getMessage());
            if (message.contains("ux_users_email_lower")) {
                userRepository.findByEmail(email).ifPresent(this::notifyExistingOwner);
                return new RegistrationResponse(email);
            }
            if (message.contains("ux_users_username_lower")) {
                throw new AccountException(Reason.USERNAME_TAKEN);
            }
            throw e;
        }
        return new RegistrationResponse(email);
    }

    private void createUser(String username, String email, String passwordHash) {
        User user = mapper.toEntity(username, email, passwordHash);
        Role userRole = roleRepository.findByName(Role.USER)
                .orElseThrow(() -> new IllegalStateException("Role USER is missing"));
        user.addRole(userRole);
        userRepository.saveAndFlush(user);
        String token = tokenService.issue(user.getId(), TokenPurpose.EMAIL_VERIFICATION, VERIFICATION_TTL);
        events.publishEvent(new UserRegistered(email, username, token));
        log.info("User registered: id={}", user.getId());
    }

    private void notifyExistingOwner(User owner) {
        events.publishEvent(new RegistrationAttemptedWithExistingEmail(owner.getEmail(), owner.getUsername(),
                owner.isEmailVerified()));
        log.info("Sign-up attempted with an already registered e-mail: userId={}", owner.getId());
    }

    /** Verifies the e-mail address. Returns false if the token is unknown, used or expired. */
    @Transactional
    public boolean verifyEmail(String rawToken) {
        return tokenService.consume(rawToken, TokenPurpose.EMAIL_VERIFICATION)
                .map(userId -> userRepository.findById(userId).map(user -> {
                    user.markEmailVerified();
                    events.publishEvent(new EmailVerified(userId));
                    log.info("E-mail verified: userId={}", userId);
                    return true;
                }).orElse(false))
                .orElse(false);
    }

    /** True if the token could still verify an address; does not consume it. */
    @Transactional(readOnly = true)
    public boolean isVerificationTokenUsable(String rawToken) {
        return tokenService.isUsable(rawToken, TokenPurpose.EMAIL_VERIFICATION);
    }

    /** Sends a new verification mail if the account exists and is unverified. Never reveals whether it does. */
    @Transactional
    public void resendVerification(String email) {
        userRepository.findByEmail(normalizeEmail(email))
                .filter(user -> !user.isEmailVerified() && user.getStatus() == AccountStatus.ACTIVE)
                .ifPresentOrElse(user -> {
                    String token = tokenService.issue(user.getId(), TokenPurpose.EMAIL_VERIFICATION,
                            VERIFICATION_TTL);
                    events.publishEvent(new VerificationResent(user.getEmail(), user.getUsername(), token));
                    log.info("Verification mail requested: userId={}", user.getId());
                }, () -> log.info("Verification resend requested for an unknown or already verified address"));
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}

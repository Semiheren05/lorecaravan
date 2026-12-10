package com.semiheren.lorecaravan.account.internal.service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.dto.AuthSession;
import com.semiheren.lorecaravan.account.internal.dto.LoginRequest;
import com.semiheren.lorecaravan.account.internal.dto.RefreshResult;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.entity.RefreshToken;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.exception.AccountException.Reason;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;
import com.semiheren.lorecaravan.account.internal.repository.RefreshTokenRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;
import com.semiheren.lorecaravan.account.internal.security.AuthCookies;
import com.semiheren.lorecaravan.account.internal.security.JwtService;
import com.semiheren.lorecaravan.account.internal.security.TokenUtil;

/** Login, refresh-token rotation with reuse detection, and logout. */
@Service
public class AuthService {

    /** A revoked token presented again within this window is treated as a parallel request, not as theft. */
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper mapper;
    private final String dummyHash;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder, JwtService jwtService, UserMapper mapper) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.mapper = mapper;
        this.dummyHash = passwordEncoder.encode("lorecaravan-dummy-password");
    }

    /** Authenticates by e-mail or username plus password. */
    @Transactional
    public AuthSession login(LoginRequest request) {
        String identifier = request.identifier().trim();
        Optional<User> found = identifier.contains("@")
                ? userRepository.findWithRolesByEmail(identifier.toLowerCase(Locale.ROOT))
                : userRepository.findWithRolesByUsername(identifier);
        boolean passwordOk = request.password().getBytes(StandardCharsets.UTF_8).length <= 72
                && passwordEncoder.matches(request.password(), found.map(User::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !passwordOk) {
            log.warn("Login failed: invalid credentials");
            throw new AccountException(Reason.INVALID_CREDENTIALS);
        }
        User user = found.get();
        if (user.getStatus() != AccountStatus.ACTIVE) {
            log.warn("Login rejected: userId={} status={}", user.getId(), user.getStatus());
            throw new AccountException(Reason.ACCOUNT_NOT_ACTIVE);
        }
        if (!user.isEmailVerified()) {
            log.info("Login rejected: userId={} e-mail not verified", user.getId());
            throw new AccountException(Reason.EMAIL_NOT_VERIFIED);
        }
        log.info("Login succeeded: userId={}", user.getId());
        return newSession(user, null);
    }

    /**
     * Rotates a refresh token. Returns {@link RefreshResult.Invalid} when the token is unknown, expired, reused
     * outside the grace window or the user is not active. A rotated token replayed within {@link #REUSE_GRACE} is a
     * parallel request: {@link RefreshResult.Grace} identifies the (active) user without issuing any new token.
     * Presenting a revoked token outside the grace window revokes all refresh tokens of that user (reuse detection).
     * This method never throws for those cases so that the revocation is committed.
     */
    @Transactional
    public RefreshResult refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        Optional<RefreshToken> found = refreshTokenRepository
                .findByTokenHashForUpdate(TokenUtil.sha256Hex(rawRefreshToken));
        if (found.isEmpty()) {
            return new RefreshResult.Invalid();
        }
        RefreshToken old = found.get();
        if (old.isRevoked()) {
            if (old.getRevokedAt().plus(REUSE_GRACE).isBefore(now)) {
                int revoked = refreshTokenRepository.revokeAllByUserId(old.getUserId(), now);
                log.warn("Refresh token reuse detected: userId={}, revoked {} tokens", old.getUserId(), revoked);
                return new RefreshResult.Invalid();
            }
            if (old.getReplacedById() == null) {
                // revoked by logout, password reset or reuse detection, not by rotation: never a parallel request
                return new RefreshResult.Invalid();
            }
            log.info("Rotated refresh token presented within grace window: userId={}", old.getUserId());
            return userRepository.findWithRolesById(old.getUserId())
                    .filter(u -> u.getStatus() == AccountStatus.ACTIVE)
                    .<RefreshResult>map(u -> new RefreshResult.Grace(mapper.toCurrentUser(u)))
                    .orElseGet(RefreshResult.Invalid::new);
        }
        if (old.isExpired(now)) {
            return new RefreshResult.Invalid();
        }
        Optional<User> user = userRepository.findWithRolesById(old.getUserId())
                .filter(u -> u.getStatus() == AccountStatus.ACTIVE);
        if (user.isEmpty()) {
            refreshTokenRepository.revokeAllByUserId(old.getUserId(), now);
            log.warn("Refresh rejected, user missing or not active: userId={}", old.getUserId());
            return new RefreshResult.Invalid();
        }
        return new RefreshResult.Rotated(newSession(user.get(), old));
    }

    /** Revokes the given refresh token (if any). */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHashForUpdate(TokenUtil.sha256Hex(rawRefreshToken))
                .filter(token -> !token.isRevoked())
                .ifPresent(token -> {
                    token.revoke(Instant.now(), null);
                    log.info("Logout: userId={}", token.getUserId());
                });
    }

    private AuthSession newSession(User user, RefreshToken replaced) {
        CurrentUser current = mapper.toCurrentUser(user);
        String raw = TokenUtil.newToken();
        Instant now = Instant.now();
        RefreshToken created = refreshTokenRepository.save(
                new RefreshToken(user.getId(), TokenUtil.sha256Hex(raw), now.plus(AuthCookies.REFRESH_TTL)));
        if (replaced != null) {
            replaced.revoke(now, created.getId());
        }
        return new AuthSession(current, jwtService.issue(current), raw);
    }
}

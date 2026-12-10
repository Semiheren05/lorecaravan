package com.semiheren.lorecaravan.account.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.internal.entity.OneTimeToken;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.repository.OneTimeTokenRepository;
import com.semiheren.lorecaravan.account.internal.security.TokenUtil;

/** Single-use tokens (e-mail verification, password reset). Only SHA-256 hashes are stored. */
@Service
public class OneTimeTokenService {

    private final OneTimeTokenRepository repository;

    public OneTimeTokenService(OneTimeTokenRepository repository) {
        this.repository = repository;
    }

    /** Creates a new token and invalidates earlier unused tokens of the same purpose. Returns the raw token. */
    @Transactional
    public String issue(Long userId, TokenPurpose purpose, Duration ttl) {
        Instant now = Instant.now();
        repository.invalidateOutstanding(userId, purpose, now);
        String raw = TokenUtil.newToken();
        repository.save(new OneTimeToken(userId, purpose, TokenUtil.sha256Hex(raw), now.plus(ttl)));
        return raw;
    }

    /** Marks the token used and returns the owning user id, or empty if unknown, used or expired. */
    @Transactional
    public Optional<Long> consume(String raw, TokenPurpose purpose) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        String hash = TokenUtil.sha256Hex(raw);
        // conditional bulk update: of any concurrent callers exactly one affects the row
        if (repository.markUsedIfUsable(hash, purpose, now) != 1) {
            return Optional.empty();
        }
        return repository.findByHashAndPurpose(hash, purpose).map(OneTimeToken::getUserId);
    }

    @Transactional(readOnly = true)
    public boolean isUsable(String raw, TokenPurpose purpose) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        Instant now = Instant.now();
        return repository.findByHashAndPurpose(TokenUtil.sha256Hex(raw), purpose)
                .filter(token -> token.isUsable(now))
                .isPresent();
    }
}

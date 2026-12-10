package com.semiheren.lorecaravan.account.internal.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import com.semiheren.lorecaravan.account.CurrentUser;

/** Issues and parses HS256 access tokens (issuer lorecaravan, 15 minutes). */
@Component
public class JwtService {

    public static final String ISSUER = "lorecaravan";
    public static final Duration ACCESS_TTL = Duration.ofMinutes(15);

    /** The well-known secret from application-dev.yml; must never be used when cookies are Secure (prod). */
    static final String DEV_DEFAULT_SECRET = "dev-only-jwt-secret-change-me-0123456789abcdef";
    private static final String LEGACY_PLACEHOLDER = "change-me-to-a-long-random-string-of-32-bytes-or-more";

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    public JwtService(LoreSecurityProperties properties) {
        byte[] secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalStateException("lorecaravan.security.jwt-secret (JWT_SECRET) must be at least 32 bytes");
        }
        if (properties.cookieSecure() && isKnownInsecureSecret(properties.jwtSecret())) {
            throw new IllegalStateException(
                    "lorecaravan.security.jwt-secret (JWT_SECRET) is a known or placeholder value; "
                            + "generate one with: openssl rand -base64 48");
        }
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> validator = JwtValidators.createDefaultWithIssuer(ISSUER);
        nimbus.setJwtValidator(validator);
        this.decoder = nimbus;
    }

    private static boolean isKnownInsecureSecret(String secret) {
        return DEV_DEFAULT_SECRET.equals(secret) || LEGACY_PLACEHOLDER.equals(secret)
                || secret.toLowerCase(java.util.Locale.ROOT).contains("change-me");
    }

    public String issue(CurrentUser user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.id()))
                .issuedAt(now)
                .expiresAt(now.plus(ACCESS_TTL))
                .claim("username", user.username())
                .claim("roles", new ArrayList<>(user.roles()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Returns the identity of a valid, unexpired token; empty otherwise. */
    public Optional<CurrentUser> parse(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            List<String> roles = jwt.getClaimAsStringList("roles");
            return Optional.of(new CurrentUser(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("username"),
                    roles == null ? new HashSet<>() : new HashSet<>(roles)));
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Access token rejected: {}", e.getMessage());
            return Optional.empty();
        }
    }
}

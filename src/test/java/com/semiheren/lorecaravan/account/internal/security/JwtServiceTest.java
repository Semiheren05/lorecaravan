package com.semiheren.lorecaravan.account.internal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import com.semiheren.lorecaravan.account.CurrentUser;

class JwtServiceTest {

    private static final String SECRET = "unit-test-jwt-secret-0123456789abcdefghij";
    private static final String OTHER_SECRET = "another-jwt-secret-0123456789abcdefghijklmn";

    private final JwtService service = new JwtService(new LoreSecurityProperties(SECRET, false));
    private final CurrentUser user = new CurrentUser(42L, "semih", Set.of("USER", "EDITOR"));

    @Test
    void uretilenToken_cozuldugundeAyniKimligiVerir() {
        String token = service.issue(user);

        assertThat(service.parse(token)).contains(user);
    }

    @Test
    void tokenOnBesDakikaGecerlidir() {
        assertThat(JwtService.ACCESS_TTL).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void suresiDolmusToken_reddedilir() {
        String token = encode(SECRET, JwtService.ISSUER, Instant.now().minusSeconds(3600),
                Instant.now().minusSeconds(600), "42");

        assertThat(service.parse(token)).isEmpty();
    }

    @Test
    void yanlisImzaliToken_reddedilir() {
        String foreign = new JwtService(new LoreSecurityProperties(OTHER_SECRET, false)).issue(user);

        assertThat(service.parse(foreign)).isEmpty();
    }

    @Test
    void yanlisIssuerliToken_reddedilir() {
        String token = encode(SECRET, "evil", Instant.now(), Instant.now().plusSeconds(600), "42");

        assertThat(service.parse(token)).isEmpty();
    }

    @Test
    void payloadiDegistirilmisToken_reddedilir() {
        String[] parts = service.issue(user).split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"iss\":\"lorecaravan\",\"sub\":\"42\",\"username\":\"semih\",\"roles\":[\"ADMIN\"],"
                        + "\"exp\":9999999999}").getBytes(StandardCharsets.UTF_8));

        assertThat(service.parse(parts[0] + "." + forgedPayload + "." + parts[2])).isEmpty();
    }

    @Test
    void algNoneToken_reddedilir() {
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        String header = enc.encodeToString("{\"alg\":\"none\"}".getBytes(StandardCharsets.UTF_8));
        String payload = enc.encodeToString(
                "{\"iss\":\"lorecaravan\",\"sub\":\"42\",\"exp\":9999999999}".getBytes(StandardCharsets.UTF_8));

        assertThat(service.parse(header + "." + payload + ".")).isEmpty();
    }

    @Test
    void sayisalOlmayanSubjectTasiyanToken_reddedilir() {
        String token = encode(SECRET, JwtService.ISSUER, Instant.now(), Instant.now().plusSeconds(600), "abc");

        assertThat(service.parse(token)).isEmpty();
    }

    @Test
    void bozukVeBosGirdiler_emptyDoner() {
        assertThat(service.parse("garbage")).isEmpty();
        assertThat(service.parse("a.b.c")).isEmpty();
        assertThat(service.parse("")).isEmpty();
    }

    @Test
    void rolsuzToken_bosRolKumesiyleCozulur() {
        String token = service.issue(new CurrentUser(1L, "norole", Set.of()));

        assertThat(service.parse(token)).get().extracting(CurrentUser::roles).isEqualTo(Set.of());
    }

    @Test
    void otuzIkiBaytinAltindakiSecret_baslatmayiReddeder() {
        assertThatThrownBy(() -> new JwtService(new LoreSecurityProperties("too-short-secret", false)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void tamOtuzIkiBaytlikSecret_kabulEdilir() {
        String secret32 = "0123456789abcdef0123456789abcdef";
        JwtService s = new JwtService(new LoreSecurityProperties(secret32, false));

        assertThat(s.parse(s.issue(user))).contains(user);
    }

    @Test
    void prodda_devVarsayilanSecret_baslatmayiReddeder() {
        assertThatThrownBy(() -> new JwtService(new LoreSecurityProperties(JwtService.DEV_DEFAULT_SECRET, true)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void prodda_eskiPlaceholderVeChangeMeIcerenSecret_baslatmayiReddeder() {
        assertThatThrownBy(() -> new JwtService(new LoreSecurityProperties(
                "change-me-to-a-long-random-string-of-32-bytes-or-more", true)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(new LoreSecurityProperties(
                "prefix-CHANGE-ME-0123456789abcdefghijklmnop", true)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void prodda_rastgeleSecret_kabulEdilir() {
        JwtService s = new JwtService(new LoreSecurityProperties("Zk3v9Qm1Xr7Tp2Ls8Nw4Hd6Bc0Fy5JaUe1Go3Ri", true));

        assertThat(s.parse(s.issue(user))).contains(user);
    }

    @Test
    void devde_devVarsayilanSecret_kabulEdilir() {
        JwtService s = new JwtService(new LoreSecurityProperties(JwtService.DEV_DEFAULT_SECRET, false));

        assertThat(s.parse(s.issue(user))).contains(user);
    }

    private static String encode(String secret, String issuer, Instant iat, Instant exp, String subject) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(subject).issuedAt(iat).expiresAt(exp)
                .claim("username", "semih").claim("roles", java.util.List.of("USER")).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}

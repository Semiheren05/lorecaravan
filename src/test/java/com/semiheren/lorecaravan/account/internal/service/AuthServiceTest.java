package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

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
import com.semiheren.lorecaravan.account.internal.security.JwtService;
import com.semiheren.lorecaravan.account.internal.security.TokenUtil;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String DUMMY_HASH = "dummy-hash";

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtService jwtService;
    @Mock UserMapper mapper;

    AuthService service;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn(DUMMY_HASH);
        service = new AuthService(userRepository, refreshTokenRepository, passwordEncoder, jwtService, mapper);
    }

    private static User user(long id, boolean verified, AccountStatus status) {
        User user = new User("semih", "semih@example.com", "stored-hash");
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "status", status);
        if (verified) {
            user.markEmailVerified();
        }
        return user;
    }

    private void stubSession(User user) {
        CurrentUser current = new CurrentUser(user.getId(), user.getUsername(), Set.of("USER"));
        when(mapper.toCurrentUser(user)).thenReturn(current);
        when(jwtService.issue(current)).thenReturn("access-jwt");
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 99L);
            return saved;
        });
    }

    private static void assertReason(Runnable action, Reason reason) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AccountException.class,
                e -> assertThat(e.getReason()).isEqualTo(reason));
    }

    // ---- login ----

    @Test
    void epostaIleGiris_epostaKucultulupAranirVeOturumDoner() {
        User user = user(1, true, AccountStatus.ACTIVE);
        stubSession(user);
        when(userRepository.findWithRolesByEmail("semih@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password-123", "stored-hash")).thenReturn(true);

        AuthSession session = service.login(new LoginRequest("  Semih@Example.COM ", "password-123", null));

        assertThat(session.accessToken()).isEqualTo("access-jwt");
        assertThat(session.refreshToken()).isNotBlank();
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(saved.capture());
        assertThat(ReflectionTestUtils.getField(saved.getValue(), "tokenHash"))
                .isEqualTo(TokenUtil.sha256Hex(session.refreshToken()));
    }

    @Test
    void kullaniciAdiIleGiris_usernameSorgusuKullanilir() {
        User user = user(1, true, AccountStatus.ACTIVE);
        stubSession(user);
        when(userRepository.findWithRolesByUsername("semih")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password-123", "stored-hash")).thenReturn(true);

        assertThat(service.login(new LoginRequest("semih", "password-123", null)).user().username())
                .isEqualTo("semih");
        verify(userRepository, never()).findWithRolesByEmail(anyString());
    }

    @Test
    void kullaniciBulunamazsa_InvalidCredentialsFirlatirVeSahteHashleKarsilastirir() {
        when(userRepository.findWithRolesByUsername("ghost")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("password-123", DUMMY_HASH)).thenReturn(false);

        assertReason(() -> service.login(new LoginRequest("ghost", "password-123", null)),
                Reason.INVALID_CREDENTIALS);
        verify(passwordEncoder).matches("password-123", DUMMY_HASH);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void yanlisSifre_InvalidCredentialsFirlatir() {
        when(userRepository.findWithRolesByUsername("semih"))
                .thenReturn(Optional.of(user(1, true, AccountStatus.ACTIVE)));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertReason(() -> service.login(new LoginRequest("semih", "wrong-password", null)),
                Reason.INVALID_CREDENTIALS);
    }

    @Test
    void yetmisIkiBaytiAsanSifre_karsilastirmadanReddedilir() {
        when(userRepository.findWithRolesByUsername("semih"))
                .thenReturn(Optional.of(user(1, true, AccountStatus.ACTIVE)));
        String tooLong = "é".repeat(37); // 74 bytes

        assertReason(() -> service.login(new LoginRequest("semih", tooLong, null)), Reason.INVALID_CREDENTIALS);
        verify(passwordEncoder, never()).matches(anyString(), eq("stored-hash"));
    }

    @Test
    void tamYetmisIkiBaytlikSifre_kabulEdilir() {
        User user = user(1, true, AccountStatus.ACTIVE);
        stubSession(user);
        String boundary = "é".repeat(36); // 72 bytes
        when(userRepository.findWithRolesByUsername("semih")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(boundary, "stored-hash")).thenReturn(true);

        assertThat(service.login(new LoginRequest("semih", boundary, null)).accessToken()).isEqualTo("access-jwt");
    }

    @Test
    void dogrulanmamisHesap_EmailNotVerifiedFirlatir() {
        when(userRepository.findWithRolesByUsername("semih"))
                .thenReturn(Optional.of(user(1, false, AccountStatus.ACTIVE)));
        when(passwordEncoder.matches(anyString(), eq("stored-hash"))).thenReturn(true);

        assertReason(() -> service.login(new LoginRequest("semih", "password-123", null)),
                Reason.EMAIL_NOT_VERIFIED);
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void bannedVeSuspendedHesap_AccountNotActiveFirlatir() {
        for (AccountStatus status : new AccountStatus[] {AccountStatus.BANNED, AccountStatus.SUSPENDED}) {
            when(userRepository.findWithRolesByUsername("semih")).thenReturn(Optional.of(user(1, true, status)));
            when(passwordEncoder.matches(anyString(), eq("stored-hash"))).thenReturn(true);

            assertReason(() -> service.login(new LoginRequest("semih", "password-123", null)),
                    Reason.ACCOUNT_NOT_ACTIVE);
        }
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void bannedHesapYanlisSifreyle_durumSizdirmazGenelHataVerir() {
        when(userRepository.findWithRolesByUsername("semih"))
                .thenReturn(Optional.of(user(1, true, AccountStatus.BANNED)));
        when(passwordEncoder.matches(anyString(), eq("stored-hash"))).thenReturn(false);

        assertReason(() -> service.login(new LoginRequest("semih", "wrong-password", null)),
                Reason.INVALID_CREDENTIALS);
    }

    // ---- refresh ----

    private static RefreshToken token(long userId, Instant expiresAt, Instant revokedAt) {
        RefreshToken token = new RefreshToken(userId, "hash", expiresAt);
        ReflectionTestUtils.setField(token, "id", 7L);
        if (revokedAt != null) {
            token.revoke(revokedAt, 8L);
        }
        return token;
    }

    private void stubFind(String raw, RefreshToken token) {
        when(refreshTokenRepository.findByTokenHashForUpdate(TokenUtil.sha256Hex(raw)))
                .thenReturn(Optional.ofNullable(token));
    }

    @Test
    void refresh_bilinmeyenToken_emptyDoner() {
        stubFind("unknown", null);

        assertThat(service.refresh("unknown")).isInstanceOf(RefreshResult.Invalid.class);
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void refresh_gecerliToken_rotasyonYapar_eskiRevokeVeYeniTokenDoner() {
        User user = user(5, true, AccountStatus.ACTIVE);
        stubSession(user);
        RefreshToken old = token(5, Instant.now().plusSeconds(3600), null);
        stubFind("old-raw", old);
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.of(user));

        RefreshResult result = service.refresh("old-raw");

        assertThat(result).isInstanceOf(RefreshResult.Rotated.class);
        AuthSession session = ((RefreshResult.Rotated) result).session();
        assertThat(session.refreshToken()).isNotEqualTo("old-raw");
        assertThat(old.isRevoked()).isTrue();
        assertThat(old.getReplacedById()).isEqualTo(99L);
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void refresh_suresiDolmusToken_emptyDonerVeKullaniciyaDokunmaz() {
        RefreshToken expired = token(5, Instant.now().minusSeconds(1), null);
        stubFind("expired", expired);

        assertThat(service.refresh("expired")).isInstanceOf(RefreshResult.Invalid.class);
        assertThat(expired.isRevoked()).isFalse();
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refresh_revokeEdilmisTokenGracePenceresiDisinda_tumTokenlariIptalEder() {
        stubFind("stolen", token(5, Instant.now().plusSeconds(3600), Instant.now().minusSeconds(11)));

        assertThat(service.refresh("stolen")).isInstanceOf(RefreshResult.Invalid.class);
        verify(refreshTokenRepository).revokeAllByUserId(eq(5L), any(Instant.class));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refresh_revokeEdilmisTokenGracePenceresiIcinde_graceDonerYeniTokenUretmezVeIptalEtmez() {
        User user = user(5, true, AccountStatus.ACTIVE);
        CurrentUser current = new CurrentUser(5L, "semih", Set.of("USER"));
        when(mapper.toCurrentUser(user)).thenReturn(current);
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.of(user));
        stubFind("parallel", token(5, Instant.now().plusSeconds(3600), Instant.now().minusSeconds(9)));

        assertThat(service.refresh("parallel")).isEqualTo(new RefreshResult.Grace(current));
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
        verify(refreshTokenRepository, never()).save(any());
        verify(jwtService, never()).issue(any());
    }

    @Test
    void refresh_logoutVeyaSifirlamaIleIptalEdilmisToken_graceIcindeBileInvalidDoner() {
        RefreshToken revoked = token(5, Instant.now().plusSeconds(3600), null);
        revoked.revoke(Instant.now(), null);
        stubFind("logged-out", revoked);

        assertThat(service.refresh("logged-out")).isInstanceOf(RefreshResult.Invalid.class);
        verify(userRepository, never()).findWithRolesById(anyLong());
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void refresh_yeniRevokeEdilmisToken_graceIcindeSayilir() {
        User user = user(5, true, AccountStatus.ACTIVE);
        when(mapper.toCurrentUser(user)).thenReturn(new CurrentUser(5L, "semih", Set.of("USER")));
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.of(user));
        stubFind("just-now", token(5, Instant.now().plusSeconds(3600), Instant.now()));

        assertThat(service.refresh("just-now")).isInstanceOf(RefreshResult.Grace.class);
        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void refresh_gracePenceresindeKullaniciAktifDegilse_invalidDoner() {
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.of(user(5, true, AccountStatus.BANNED)));
        stubFind("parallel", token(5, Instant.now().plusSeconds(3600), Instant.now().minusSeconds(2)));

        assertThat(service.refresh("parallel")).isInstanceOf(RefreshResult.Invalid.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refresh_kullaniciAktifDegilse_tumTokenlarIptalEdilirVeEmptyDoner() {
        stubFind("banned", token(5, Instant.now().plusSeconds(3600), null));
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.of(user(5, true, AccountStatus.BANNED)));

        assertThat(service.refresh("banned")).isInstanceOf(RefreshResult.Invalid.class);
        verify(refreshTokenRepository).revokeAllByUserId(eq(5L), any(Instant.class));
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refresh_kullaniciSilinmisse_tumTokenlarIptalEdilirVeEmptyDoner() {
        stubFind("orphan", token(5, Instant.now().plusSeconds(3600), null));
        when(userRepository.findWithRolesById(5L)).thenReturn(Optional.empty());

        assertThat(service.refresh("orphan")).isInstanceOf(RefreshResult.Invalid.class);
        verify(refreshTokenRepository).revokeAllByUserId(eq(5L), any(Instant.class));
    }

    // ---- logout ----

    @Test
    void logout_nullVeBosToken_hicbirSeyYapmaz() {
        service.logout(null);
        service.logout("   ");

        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    void logout_gecerliToken_revokeEder() {
        RefreshToken active = token(5, Instant.now().plusSeconds(3600), null);
        stubFind("raw", active);

        service.logout("raw");

        assertThat(active.isRevoked()).isTrue();
    }

    @Test
    void logout_zatenRevokeEdilmisToken_revokeZamaniniDegistirmez() {
        Instant earlier = Instant.now().minusSeconds(60);
        RefreshToken revoked = token(5, Instant.now().plusSeconds(3600), earlier);
        stubFind("raw", revoked);

        service.logout("raw");

        assertThat(revoked.getRevokedAt()).isEqualTo(earlier);
    }

    @Test
    void logout_bilinmeyenToken_sessizceGecer() {
        stubFind("nope", null);

        service.logout("nope");

        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }
}

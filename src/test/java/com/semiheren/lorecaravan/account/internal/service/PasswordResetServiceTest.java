package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.account.internal.dto.ResetPasswordRequest;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.event.PasswordResetRequested;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.exception.AccountException.Reason;
import com.semiheren.lorecaravan.account.internal.repository.RefreshTokenRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock OneTimeTokenService tokenService;
    @Mock PasswordEncoder passwordEncoder;
    @Mock ApplicationEventPublisher events;
    @InjectMocks PasswordResetService service;

    private static User user(AccountStatus status) {
        User user = new User("semih", "semih@example.com", "old-hash");
        ReflectionTestUtils.setField(user, "id", 3L);
        ReflectionTestUtils.setField(user, "status", status);
        return user;
    }

    private static ResetPasswordRequest reset(String token) {
        return new ResetPasswordRequest(token, "new-password-1", "new-password-1");
    }

    @Test
    void requestReset_aktifKullanici_tokenUretirVeEventYayinlar() {
        when(userRepository.findByEmail("semih@example.com")).thenReturn(Optional.of(user(AccountStatus.ACTIVE)));
        when(tokenService.issue(3L, TokenPurpose.PASSWORD_RESET, PasswordResetService.RESET_TTL))
                .thenReturn("reset-token");

        service.requestReset(" Semih@Example.com ");

        verify(events).publishEvent(new PasswordResetRequested("semih@example.com", "semih", "reset-token"));
    }

    @Test
    void requestReset_olmayanVeBannedKullanici_hicbirseyYapmaz() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("banned@example.com")).thenReturn(Optional.of(user(AccountStatus.BANNED)));

        service.requestReset("ghost@example.com");
        service.requestReset("banned@example.com");

        verifyNoInteractions(tokenService, events);
    }

    @Test
    void resetPassword_gecersizToken_InvalidTokenFirlatir() {
        when(tokenService.consume("bad", TokenPurpose.PASSWORD_RESET)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(reset("bad"))).isInstanceOfSatisfying(AccountException.class,
                e -> assertThat(e.getReason()).isEqualTo(Reason.INVALID_TOKEN));
        verifyNoInteractions(passwordEncoder, refreshTokenRepository);
    }

    @Test
    void resetPassword_tokenVarAmaKullaniciYoksa_InvalidTokenFirlatir() {
        when(tokenService.consume("tok", TokenPurpose.PASSWORD_RESET)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(reset("tok"))).isInstanceOfSatisfying(AccountException.class,
                e -> assertThat(e.getReason()).isEqualTo(Reason.INVALID_TOKEN));
    }

    @Test
    void resetPassword_gecerliToken_hashiDegistirirVeTumRefreshTokenlariIptalEder() {
        User user = user(AccountStatus.ACTIVE);
        when(tokenService.consume("tok", TokenPurpose.PASSWORD_RESET)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password-1")).thenReturn("new-hash");
        when(refreshTokenRepository.revokeAllByUserId(eq(3L), any(Instant.class))).thenAnswer(inv -> {
            // the hash must already be set when the (auto-flushing) bulk update runs
            assertThat(user.getPasswordHash()).isEqualTo("new-hash");
            return 2;
        });

        service.resetPassword(reset("tok"));

        InOrder order = inOrder(tokenService, passwordEncoder, refreshTokenRepository);
        order.verify(tokenService).consume("tok", TokenPurpose.PASSWORD_RESET);
        order.verify(passwordEncoder).encode("new-password-1");
        order.verify(refreshTokenRepository).revokeAllByUserId(eq(3L), any(Instant.class));
    }

    @Test
    void isResetTokenValid_tokenServisineDelegeEder() {
        when(tokenService.isUsable("tok", TokenPurpose.PASSWORD_RESET)).thenReturn(true);
        when(tokenService.isUsable(null, TokenPurpose.PASSWORD_RESET)).thenReturn(false);

        assertThat(service.isResetTokenValid("tok")).isTrue();
        assertThat(service.isResetTokenValid(null)).isFalse();
    }
}

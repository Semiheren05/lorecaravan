package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.account.internal.dto.RegisterRequest;
import com.semiheren.lorecaravan.account.internal.dto.RegistrationResponse;
import com.semiheren.lorecaravan.account.internal.entity.AccountStatus;
import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.event.RegistrationAttemptedWithExistingEmail;
import com.semiheren.lorecaravan.account.internal.event.UserRegistered;
import com.semiheren.lorecaravan.account.internal.event.VerificationResent;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.exception.AccountException.Reason;
import com.semiheren.lorecaravan.account.internal.mapper.UserMapper;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock OneTimeTokenService tokenService;
    @Spy UserMapper mapper = new UserMapper();
    @Mock ApplicationEventPublisher events;
    @Mock PlatformTransactionManager transactionManager;
    @InjectMocks RegistrationService service;

    private static RegisterRequest request(String username, String email) {
        return new RegisterRequest(username, email, "long-enough-pass", "long-enough-pass", true);
    }

    private static User user(AccountStatus status, boolean verified) {
        User user = new User("semih", "semih@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 3L);
        ReflectionTestUtils.setField(user, "status", status);
        if (verified) {
            user.markEmailVerified();
        }
        return user;
    }

    private static void assertReason(Runnable action, Reason reason) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(AccountException.class,
                e -> assertThat(e.getReason()).isEqualTo(reason));
    }

    @Test
    void normalizeEmail_kirparVeKucultur() {
        assertThat(RegistrationService.normalizeEmail("  Semih@Example.COM ")).isEqualTo("semih@example.com");
    }

    @Test
    void register_mutluYol_kullaniciKaydedilirVeEventYayinlanir() {
        Role userRole = mock(Role.class);
        when(userRepository.existsByUsername("Semih")).thenReturn(false);
        when(passwordEncoder.encode("long-enough-pass")).thenReturn("encoded");
        when(roleRepository.findByName(Role.USER)).thenReturn(Optional.of(userRole));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 11L);
            return saved;
        });
        when(tokenService.issue(11L, TokenPurpose.EMAIL_VERIFICATION, RegistrationService.VERIFICATION_TTL))
                .thenReturn("raw-token");

        RegistrationResponse response = service.register(request("  Semih ", " Semih@Example.com "));

        assertThat(response.email()).isEqualTo("semih@example.com");
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("Semih");
        assertThat(saved.getValue().getEmail()).isEqualTo("semih@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("encoded");
        assertThat(saved.getValue().isEmailVerified()).isFalse();
        assertThat(saved.getValue().getRoles()).containsExactly(userRole);
        verify(events).publishEvent(new UserRegistered("semih@example.com", "Semih", "raw-token"));
    }

    @Test
    void register_kullaniciAdiAlinmissa_UsernameTakenFirlatir() {
        when(userRepository.existsByUsername("semih")).thenReturn(true);

        assertReason(() -> service.register(request("semih", "new@example.com")), Reason.USERNAME_TAKEN);
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    void register_epostaAlinmissa_ayniYanitiVerirKullaniciOlusturmazVeBilgilendirmeEventiYayinlar() {
        when(userRepository.existsByUsername("semih")).thenReturn(false);
        when(passwordEncoder.encode("long-enough-pass")).thenReturn("encoded");
        when(userRepository.findByEmail("semih@example.com"))
                .thenReturn(Optional.of(user(AccountStatus.ACTIVE, false)));

        RegistrationResponse response = service.register(request("semih", "SEMIH@example.com"));

        assertThat(response.email()).isEqualTo("semih@example.com");
        verify(passwordEncoder).encode("long-enough-pass");
        verify(userRepository, never()).saveAndFlush(any());
        verify(events).publishEvent(new RegistrationAttemptedWithExistingEmail("semih@example.com", "semih", false));
        verify(events, never()).publishEvent(any(UserRegistered.class));
        verifyNoInteractions(tokenService);
    }

    @Test
    void register_hemKullaniciAdiHemEpostaAlinmissa_yalnizcaUsernameTakenFirlatirVeEventYoktur() {
        when(userRepository.existsByUsername("semih")).thenReturn(true);

        assertReason(() -> service.register(request("semih", "semih@example.com")), Reason.USERNAME_TAKEN);
        verify(userRepository, never()).findByEmail(anyString());
        verifyNoInteractions(events);
    }

    @Test
    void register_USERRoluYoksa_IllegalStateExceptionFirlatir() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(roleRepository.findByName(Role.USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(request("semih", "semih@example.com")))
                .isInstanceOf(IllegalStateException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_yarisDurumundaEpostaIndeksiIhlalEdilirse_ayniYanitVerirVeBilgilendirir() {
        stubUntilSave();
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x",
                new RuntimeException("duplicate key value violates unique constraint \"ux_users_email_lower\"")));
        when(userRepository.findByEmail("semih@example.com"))
                .thenReturn(Optional.empty(), Optional.of(user(AccountStatus.ACTIVE, true)));

        RegistrationResponse response = service.register(request("semih", "semih@example.com"));

        assertThat(response.email()).isEqualTo("semih@example.com");
        verify(events).publishEvent(new RegistrationAttemptedWithExistingEmail("semih@example.com", "semih", true));
        verify(events, never()).publishEvent(any(UserRegistered.class));
    }

    @Test
    void register_yarisDurumundaKullaniciAdiIndeksiIhlalEdilirse_UsernameTakenFirlatir() {
        stubUntilSave();
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x",
                new RuntimeException("duplicate key value violates unique constraint \"ux_users_username_lower\"")));

        assertReason(() -> service.register(request("semih", "semih@example.com")), Reason.USERNAME_TAKEN);
    }

    @Test
    void register_taniniyamayanVeriButunlugu_ihlaliOlduguGibiFirlatilir() {
        stubUntilSave();
        DataIntegrityViolationException other = new DataIntegrityViolationException("x",
                new RuntimeException("null value in column"));
        when(userRepository.saveAndFlush(any())).thenThrow(other);

        assertThatThrownBy(() -> service.register(request("semih", "semih@example.com"))).isSameAs(other);
        verifyNoInteractions(events);
    }

    private void stubUntilSave() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(roleRepository.findByName(Role.USER)).thenReturn(Optional.of(mock(Role.class)));
    }

    // ---- verifyEmail ----

    @Test
    void verifyEmail_gecerliToken_kullaniciyiDogrulananIsaretler() {
        User user = user(AccountStatus.ACTIVE, false);
        when(tokenService.consume("tok", TokenPurpose.EMAIL_VERIFICATION)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.of(user));

        assertThat(service.verifyEmail("tok")).isTrue();
        assertThat(user.isEmailVerified()).isTrue();
    }

    @Test
    void verifyEmail_gecersizToken_falseDoner() {
        when(tokenService.consume("bad", TokenPurpose.EMAIL_VERIFICATION)).thenReturn(Optional.empty());

        assertThat(service.verifyEmail("bad")).isFalse();
        verifyNoInteractions(userRepository);
    }

    @Test
    void verifyEmail_tokenVarAmaKullaniciSilinmis_falseDoner() {
        when(tokenService.consume("tok", TokenPurpose.EMAIL_VERIFICATION)).thenReturn(Optional.of(3L));
        when(userRepository.findById(3L)).thenReturn(Optional.empty());

        assertThat(service.verifyEmail("tok")).isFalse();
    }

    // ---- resendVerification ----

    @Test
    void resendVerification_dogrulanmamisAktifKullanici_yeniTokenVeEventUretir() {
        when(userRepository.findByEmail("semih@example.com"))
                .thenReturn(Optional.of(user(AccountStatus.ACTIVE, false)));
        when(tokenService.issue(3L, TokenPurpose.EMAIL_VERIFICATION, RegistrationService.VERIFICATION_TTL))
                .thenReturn("new-token");

        service.resendVerification(" SEMIH@example.com ");

        verify(events).publishEvent(new VerificationResent("semih@example.com", "semih", "new-token"));
    }

    @Test
    void resendVerification_dogrulanmisBannedVeOlmayanHesap_hicbirSeyGondermez() {
        when(userRepository.findByEmail("verified@example.com"))
                .thenReturn(Optional.of(user(AccountStatus.ACTIVE, true)));
        when(userRepository.findByEmail("banned@example.com"))
                .thenReturn(Optional.of(user(AccountStatus.BANNED, false)));
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Optional.empty());

        service.resendVerification("verified@example.com");
        service.resendVerification("banned@example.com");
        service.resendVerification("ghost@example.com");

        verifyNoInteractions(tokenService, events);
    }
}

package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.account.internal.entity.OneTimeToken;
import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;
import com.semiheren.lorecaravan.account.internal.repository.OneTimeTokenRepository;
import com.semiheren.lorecaravan.account.internal.security.TokenUtil;

@ExtendWith(MockitoExtension.class)
class OneTimeTokenServiceTest {

    @Mock OneTimeTokenRepository repository;
    @InjectMocks OneTimeTokenService service;

    @Test
    void issue_oncekiTokenlariGecersizKilarVeSadeceHashSaklar() {
        String raw = service.issue(3L, TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        verify(repository).invalidateOutstanding(eq(3L), eq(TokenPurpose.PASSWORD_RESET), any(Instant.class));
        ArgumentCaptor<OneTimeToken> saved = ArgumentCaptor.forClass(OneTimeToken.class);
        verify(repository).save(saved.capture());
        assertThat(ReflectionTestUtils.getField(saved.getValue(), "tokenHash")).isEqualTo(TokenUtil.sha256Hex(raw))
                .isNotEqualTo(raw);
        assertThat(saved.getValue().isUsable(Instant.now())).isTrue();
        assertThat(saved.getValue().isUsable(Instant.now().plus(Duration.ofHours(2)))).isFalse();
    }

    @Test
    void consume_nullVeBosToken_emptyDonerVeVeritabaninaGitmez() {
        assertThat(service.consume(null, TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        assertThat(service.consume("  ", TokenPurpose.EMAIL_VERIFICATION)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void consume_kullanilabilirToken_atomikGuncellenirVeKullaniciIdDoner() {
        OneTimeToken token = new OneTimeToken(3L, TokenPurpose.PASSWORD_RESET, "h", Instant.now().plusSeconds(60));
        String hash = TokenUtil.sha256Hex("raw");
        when(repository.markUsedIfUsable(eq(hash), eq(TokenPurpose.PASSWORD_RESET), any(Instant.class)))
                .thenReturn(1);
        when(repository.findByHashAndPurpose(hash, TokenPurpose.PASSWORD_RESET)).thenReturn(Optional.of(token));

        assertThat(service.consume("raw", TokenPurpose.PASSWORD_RESET)).contains(3L);
    }

    @Test
    void consume_kosulluGuncellemeSatirEtkilemezse_emptyDonerVeTokenOkunmaz() {
        String hash = TokenUtil.sha256Hex("raw");
        when(repository.markUsedIfUsable(eq(hash), eq(TokenPurpose.PASSWORD_RESET), any(Instant.class)))
                .thenReturn(0);

        assertThat(service.consume("raw", TokenPurpose.PASSWORD_RESET)).isEmpty();
        verify(repository, never()).findByHashAndPurpose(any(), any());
    }

    @Test
    void isUsable_suresiDolmusToken_false() {
        OneTimeToken token = new OneTimeToken(3L, TokenPurpose.PASSWORD_RESET, "h", Instant.now().minusSeconds(1));
        when(repository.findByHashAndPurpose(TokenUtil.sha256Hex("raw"), TokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(token));

        assertThat(service.isUsable("raw", TokenPurpose.PASSWORD_RESET)).isFalse();
    }

    @Test
    void isUsable_bilinmeyenToken_false() {
        when(repository.findByHashAndPurpose(any(), any())).thenReturn(Optional.empty());

        assertThat(service.isUsable("raw", TokenPurpose.EMAIL_VERIFICATION)).isFalse();
        assertThat(service.isUsable(null, TokenPurpose.EMAIL_VERIFICATION)).isFalse();
    }
}

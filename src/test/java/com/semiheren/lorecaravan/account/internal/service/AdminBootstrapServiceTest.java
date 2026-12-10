package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.event.EmailVerified;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminBootstrapServiceTest {

    @Mock
    UserRepository userRepository;
    @Mock
    RoleRepository roleRepository;
    @Mock
    Role adminRole;
    @Mock
    PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        when(adminRole.getName()).thenReturn(Role.ADMIN);
        when(roleRepository.findByName(Role.ADMIN)).thenReturn(Optional.of(adminRole));
    }

    private AdminBootstrapService service(String emails) {
        return new AdminBootstrapService(new AdminProperties(emails), userRepository, roleRepository, transactionManager);
    }

    private User user(long id, String email, boolean verified) {
        User user = new User("user" + id, email, "hash");
        ReflectionTestUtils.setField(user, "id", id);
        if (verified) {
            user.markEmailVerified();
        }
        when(userRepository.findWithRolesByEmail(email.toLowerCase())).thenReturn(Optional.of(user));
        when(userRepository.findWithRolesById(id)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void listedeOlanDogrulanmisKullanici_adminOlur() {
        User user = user(1, "a@x.com", true);

        service("a@x.com").onApplicationReady();

        assertThat(user.getRoles()).containsExactly(adminRole);
    }

    @Test
    void dogrulanmamisKullanici_adminOlmaz() {
        User user = user(1, "a@x.com", false);

        service("a@x.com").onApplicationReady();

        assertThat(user.getRoles()).isEmpty();
        verify(roleRepository, never()).findByName(anyString());
    }

    @Test
    void listedeOlmayanKullanici_adminOlmaz() {
        user(1, "a@x.com", true);
        User other = user(2, "c@z.com", true);

        service("a@x.com").onApplicationReady();

        assertThat(other.getRoles()).isEmpty();
        verify(userRepository, never()).findWithRolesByEmail("c@z.com");
    }

    @Test
    void emailDogrulandigindaListedeDegilseAdminOlmaz() {
        User other = user(2, "c@z.com", true);

        service("a@x.com").onEmailVerified(new EmailVerified(2));

        assertThat(other.getRoles()).isEmpty();
    }

    @Test
    void emailDogrulandigindaListedeVeDogrulanmisIse_adminOlur() {
        User user = user(3, "b@y.com", true);

        service("a@x.com,b@y.com").onEmailVerified(new EmailVerified(3));

        assertThat(user.getRoles()).containsExactly(adminRole);
    }

    @Test
    void emailDogrulandigindaDogrulamaIsaretlenmemisseAdminOlmaz() {
        User user = user(3, "b@y.com", false);

        service("b@y.com").onEmailVerified(new EmailVerified(3));

        assertThat(user.getRoles()).isEmpty();
    }

    @Test
    void buyukKucukHarfVeBosluklu_liste_normalizeEdilir() {
        User first = user(1, "a@x.com", true);
        User second = user(2, "b@y.com", true);

        service(" A@x.com , B@Y.com ").onApplicationReady();

        verify(userRepository).findWithRolesByEmail("a@x.com");
        verify(userRepository).findWithRolesByEmail("b@y.com");
        assertThat(first.getRoles()).containsExactly(adminRole);
        assertThat(second.getRoles()).containsExactly(adminRole);
    }

    @Test
    void veritabandaKarisikHarfliEmail_listeyleEslesir() {
        User user = new User("mixed", "Admin@X.COM", "hash");
        user.markEmailVerified();
        when(userRepository.findWithRolesByEmail("admin@x.com")).thenReturn(Optional.of(user));

        service("ADMIN@x.com").onApplicationReady();

        assertThat(user.getRoles()).containsExactly(adminRole);
    }

    @Test
    void ikinciCalistirma_idempotent_rolTekrarVerilmez() {
        User user = user(1, "a@x.com", true);
        AdminBootstrapService service = service("a@x.com");

        service.onApplicationReady();
        service.onApplicationReady();

        assertThat(user.getRoles()).hasSize(1);
        verify(roleRepository, times(1)).findByName(Role.ADMIN);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", " , ,, "})
    void bosListe_hicbirseyYapmaz(String emails) {
        AdminBootstrapService service = service(emails);

        service.onApplicationReady();
        service.onEmailVerified(new EmailVerified(1));

        verifyNoInteractions(userRepository, roleRepository);
    }

    @Test
    void adminRoluVeritabaninda_yoksa_hataFirlatmazVeRolEklenmez() {
        User user = user(1, "a@x.com", true);
        when(roleRepository.findByName(Role.ADMIN)).thenReturn(Optional.empty());

        assertThatCode(() -> service("a@x.com").onApplicationReady()).doesNotThrowAnyException();
        assertThat(user.getRoles()).isEmpty();
    }

    @Test
    void sorguHatasi_acilisiDurdurmaz() {
        when(userRepository.findWithRolesByEmail(anyString())).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> service("a@x.com").onApplicationReady()).doesNotThrowAnyException();
    }

    @Test
    void emailDogrulamaSorguHatasi_firlatmaz() {
        when(userRepository.findWithRolesById(1L)).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> service("a@x.com").onEmailVerified(new EmailVerified(1))).doesNotThrowAnyException();
    }

    @Test
    void listedenCikarilanAdres_mevcutRolunuKaybetmez() {
        User user = user(1, "a@x.com", true);
        user.addRole(adminRole);

        service("baska@x.com").onApplicationReady();

        assertThat(user.getRoles()).containsExactly(adminRole);
    }
}

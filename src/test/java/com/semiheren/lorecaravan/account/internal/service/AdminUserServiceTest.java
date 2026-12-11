package com.semiheren.lorecaravan.account.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;

import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminUserServiceTest {

    private static final long ADMIN = 1L;
    private static final long TARGET = 2L;

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;

    private AdminUserService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new AdminUserService(userRepository, roleRepository);
        user = new User("target", "target@example.test", "hash");
        when(userRepository.findWithRolesById(TARGET)).thenReturn(Optional.of(user));
        for (String name : new String[] {"EDITOR", "MODERATOR", "DEVELOPER"}) {
            Role role = role(name);
            when(roleRepository.findByName(name)).thenReturn(Optional.of(role));
        }
    }

    private static Role role(String name) {
        Role role = mock(Role.class);
        when(role.getName()).thenReturn(name);
        return role;
    }

    private boolean has(String name) {
        return user.getRoles().stream().anyMatch(r -> r.getName().equals(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"EDITOR", "MODERATOR", "DEVELOPER"})
    void atanabilirRol_verilir(String name) {
        service.changeRole(ADMIN, TARGET, name, true);

        assertThat(has(name)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"EDITOR", "MODERATOR", "DEVELOPER"})
    void atanabilirRol_alinir(String name) {
        user.addRole(role(name));

        service.changeRole(ADMIN, TARGET, name, false);

        assertThat(has(name)).isFalse();
    }

    @Test
    void ikinciVerme_idempotent_rolTekKalir() {
        service.changeRole(ADMIN, TARGET, "EDITOR", true);
        service.changeRole(ADMIN, TARGET, "EDITOR", true);

        assertThat(user.getRoles()).hasSize(1);
        verify(roleRepository).findByName("EDITOR");
    }

    @Test
    void olmayanRoluAlma_idempotent_hataVermez() {
        service.changeRole(ADMIN, TARGET, "EDITOR", false);

        assertThat(user.getRoles()).isEmpty();
    }

    @Test
    void almaIkinciKez_idempotent() {
        user.addRole(role("EDITOR"));

        service.changeRole(ADMIN, TARGET, "EDITOR", false);
        service.changeRole(ADMIN, TARGET, "EDITOR", false);

        assertThat(has("EDITOR")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "USER", "editor", "", "ROLE_EDITOR", "UNKNOWN"})
    @NullSource
    void atanamazRol_400(String name) {
        assertThatThrownBy(() -> service.changeRole(ADMIN, TARGET, name, true))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.changeRole(ADMIN, TARGET, name, false))
                .isInstanceOf(BadRequestException.class);

        assertThat(user.getRoles()).isEmpty();
    }

    @Test
    void kendiRolunuDegistirme_403() {
        assertThatThrownBy(() -> service.changeRole(ADMIN, ADMIN, "EDITOR", true))
                .isInstanceOf(ForbiddenException.class);
        verify(userRepository, never()).findWithRolesById(any());
    }

    @Test
    void gecersizRolKendiRolundenOnceKontrolEdilir_400() {
        assertThatThrownBy(() -> service.changeRole(ADMIN, ADMIN, "ADMIN", true))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void olmayanKullanici_404() {
        assertThatThrownBy(() -> service.changeRole(ADMIN, 999L, "EDITOR", true))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void veritabaninda_rolYoksa_illegalState() {
        when(roleRepository.findByName("EDITOR")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeRole(ADMIN, TARGET, "EDITOR", true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void arama_bosSonuc_sayfalarSifir() {
        when(userRepository.countSearch("%%")).thenReturn(0L);
        when(userRepository.searchIds(org.mockito.ArgumentMatchers.eq("%%"), any(Pageable.class)))
                .thenReturn(java.util.List.of());

        var list = service.search(null, null, ADMIN);

        assertThat(list.items()).isEmpty();
        assertThat(list.totalPages()).isZero();
        assertThat(list.query()).isEmpty();
    }

    @Test
    void arama_ozelKarakterler_likeIcinKacirilirVeKucultulur() {
        when(userRepository.countSearch("%a!%b!_c!!d%")).thenReturn(0L);
        when(userRepository.searchIds(org.mockito.ArgumentMatchers.eq("%a!%b!_c!!d%"), any(Pageable.class)))
                .thenReturn(java.util.List.of());

        var list = service.search("  A%B_C!D  ", "0", ADMIN);

        assertThat(list.query()).isEqualTo("A%B_C!D");
        verify(userRepository).countSearch("%a!%b!_c!!d%");
    }

    @Test
    void arama_cokUzunSorgu_100KarakterdeKesilir() {
        var list = service.search("a".repeat(300), null, ADMIN);

        assertThat(list.query()).hasSize(100);
    }

    @Test
    void arama_toplamSayfaYukariYuvarlanir() {
        when(userRepository.countSearch("%%")).thenReturn(26L);

        var list = service.search("", null, ADMIN);

        assertThat(list.totalPages()).isEqualTo(2);
        assertThat(list.hasNext()).isTrue();
        assertThat(list.hasPrevious()).isFalse();
    }
}

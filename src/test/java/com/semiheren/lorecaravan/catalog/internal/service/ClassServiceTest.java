package com.semiheren.lorecaravan.catalog.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.semiheren.lorecaravan.catalog.internal.dto.ClassForm;
import com.semiheren.lorecaravan.catalog.internal.entity.GameClass;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.repository.GameClassRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

@ExtendWith(MockitoExtension.class)
class ClassServiceTest {

    @Mock GameClassRepository classRepository;
    @Mock GameRepository gameRepository;

    ClassService service;

    @BeforeEach
    void setUp() {
        service = new ClassService(classRepository, gameRepository);
    }

    private ClassForm form(String name, String slug, Integer order) {
        ClassForm form = new ClassForm();
        form.setName(name);
        form.setSlug(slug);
        form.setSortOrder(order);
        return form;
    }

    private GameClass saved() {
        ArgumentCaptor<GameClass> captor = ArgumentCaptor.forClass(GameClass.class);
        verify(classRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void slugBosIse_addanTuretilir() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.save(any(GameClass.class))).thenAnswer(i -> i.getArgument(0));

        service.add(1L, form("  Büyücü Şövalye ", "", 3));

        GameClass saved = saved();
        assertThat(saved.getSlug()).isEqualTo("buyucu-sovalye");
        assertThat(saved.getName()).isEqualTo("Büyücü Şövalye");
        assertThat(saved.getSortOrder()).isEqualTo(3);
    }

    @Test
    void verilenSlug_normalizeEdilir() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.save(any(GameClass.class))).thenAnswer(i -> i.getArgument(0));

        service.add(1L, form("Warrior", " My Slug!! ", null));

        assertThat(saved().getSlug()).isEqualTo("my-slug");
        assertThat(saved().getSortOrder()).isZero();
    }

    @Test
    void cakisanSlug_slugTakenFirlatir() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.existsByGameIdAndSlug(1L, "warrior")).thenReturn(true);

        assertThatThrownBy(() -> service.add(1L, form("Warrior", null, 0)))
                .isInstanceOfSatisfying(CatalogException.class,
                        e -> assertThat(e.getReason()).isEqualTo(CatalogException.Reason.SLUG_TAKEN));

        verify(classRepository, never()).save(any());
    }

    @Test
    void slugBosCikarsa_slugTakenFirlatir() {
        when(gameRepository.existsById(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.add(1L, form("!!!", null, 0))).isInstanceOf(CatalogException.class);
    }

    @Test
    void olmayanOyunaEkleme_notFoundFirlatir() {
        when(gameRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> service.add(9L, form("A", null, 0))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void silme_basariliysaHataYok() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.deleteByIdAndGameId(5L, 1L)).thenReturn(1);

        service.delete(1L, 5L);

        verify(classRepository).deleteByIdAndGameId(5L, 1L);
    }

    @Test
    void baskaOyununSinifiniSilme_notFoundFirlatir() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.deleteByIdAndGameId(5L, 1L)).thenReturn(0);

        assertThatThrownBy(() -> service.delete(1L, 5L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void kullanimdakiSinif_butunlukHatasiniYukariVerir() {
        when(gameRepository.existsById(1L)).thenReturn(true);
        when(classRepository.deleteByIdAndGameId(5L, 1L)).thenThrow(new DataIntegrityViolationException("fk"));

        assertThatThrownBy(() -> service.delete(1L, 5L)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void liste_olmayanOyundaNotFound() {
        when(gameRepository.existsById(9L)).thenReturn(false);

        assertThatThrownBy(() -> service.list(9L)).isInstanceOf(NotFoundException.class);
    }
}

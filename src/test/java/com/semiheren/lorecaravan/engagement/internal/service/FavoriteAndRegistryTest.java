package com.semiheren.lorecaravan.engagement.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetResolver;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.repository.FavoriteRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

@ExtendWith(MockitoExtension.class)
class FavoriteAndRegistryTest {

    @Mock FavoriteRepository favoriteRepository;
    @Mock EngagementApi engagementApi;
    @Mock TargetResolver buildResolver;
    @Mock TargetResolver recipeResolver;

    private TargetInfo info(TargetType type, boolean visible) {
        return new TargetInfo(type, 1L, 2L, 3L, visible, "/u/" + type, "T");
    }

    // ---- TargetRegistry

    @Test
    void registry_tipiDestekleyenCozucuyuBulur() {
        when(buildResolver.supports(TargetType.RECIPE)).thenReturn(false);
        when(recipeResolver.supports(TargetType.RECIPE)).thenReturn(true);

        TargetRegistry registry = new TargetRegistry(List.of(buildResolver, recipeResolver));

        assertThat(registry.resolverFor(TargetType.RECIPE)).isSameAs(recipeResolver);
    }

    @Test
    void registry_cozucuYoksa_notFoundFirlatir() {
        when(buildResolver.supports(TargetType.RECIPE)).thenReturn(false);
        TargetRegistry registry = new TargetRegistry(List.of(buildResolver));

        assertThatThrownBy(() -> registry.resolverFor(TargetType.RECIPE)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void registry_gorunurIcerigiDoner() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        TargetInfo info = info(TargetType.BUILD, true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info));

        assertThat(new TargetRegistry(List.of(buildResolver)).requireVisible(TargetType.BUILD, 1L)).isSameAs(info);
    }

    @Test
    void registry_gizliVeOlmayanIcerik_notFoundFirlatir() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info(TargetType.BUILD, false)));
        when(buildResolver.resolve(2L)).thenReturn(Optional.empty());
        TargetRegistry registry = new TargetRegistry(List.of(buildResolver));

        assertThatThrownBy(() -> registry.requireVisible(TargetType.BUILD, 1L)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> registry.requireVisible(TargetType.BUILD, 2L)).isInstanceOf(NotFoundException.class);
    }

    // ---- FavoriteService

    @Test
    void favori_ekler_veTekrarindaHataVermez() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info(TargetType.BUILD, true)));
        when(favoriteRepository.insertIgnore(9L, "BUILD", 1L)).thenReturn(1, 0);
        FavoriteService service = new FavoriteService(favoriteRepository,
                new TargetRegistry(List.of(buildResolver)), engagementApi);

        service.favorite(9L, TargetType.BUILD, 1L);
        var second = service.favorite(9L, TargetType.BUILD, 1L);

        assertThat(second.targetUrl()).isEqualTo("/u/BUILD");
        verify(engagementApi, org.mockito.Mockito.times(2)).state(9L, TargetType.BUILD, 1L);
    }

    @Test
    void gorunmezIcerigiFavorilemek_notFoundFirlatirVeYazmaz() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info(TargetType.BUILD, false)));
        FavoriteService service = new FavoriteService(favoriteRepository,
                new TargetRegistry(List.of(buildResolver)), engagementApi);

        assertThatThrownBy(() -> service.favorite(9L, TargetType.BUILD, 1L)).isInstanceOf(NotFoundException.class);

        verify(favoriteRepository, never()).insertIgnore(9L, "BUILD", 1L);
    }

    @Test
    void favoridenCikarmak_gorunmezIcerikteDeCalisir() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info(TargetType.BUILD, false)));
        when(favoriteRepository.deleteFavorite(9L, TargetType.BUILD, 1L)).thenReturn(1);
        FavoriteService service = new FavoriteService(favoriteRepository,
                new TargetRegistry(List.of(buildResolver)), engagementApi);

        var result = service.unfavorite(9L, TargetType.BUILD, 1L);

        assertThat(result.targetUrl()).isEqualTo("/u/BUILD");
        verify(favoriteRepository).deleteFavorite(9L, TargetType.BUILD, 1L);
    }

    @Test
    void kendiIceriginiFavorileyenYazar_canVoteFalse() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.of(info(TargetType.BUILD, true)));
        FavoriteService service = new FavoriteService(favoriteRepository,
                new TargetRegistry(List.of(buildResolver)), engagementApi);

        assertThat(service.favorite(2L, TargetType.BUILD, 1L).canVote()).isFalse();
        assertThat(service.unfavorite(2L, TargetType.BUILD, 1L).canVote()).isFalse();
        assertThat(service.favorite(9L, TargetType.BUILD, 1L).canVote()).isTrue();
    }

    @Test
    void favoridenCikarmak_icerikSilinmisseUrlKokeDuser() {
        when(buildResolver.supports(TargetType.BUILD)).thenReturn(true);
        when(buildResolver.resolve(1L)).thenReturn(Optional.empty());
        FavoriteService service = new FavoriteService(favoriteRepository,
                new TargetRegistry(List.of(buildResolver)), engagementApi);

        assertThat(service.unfavorite(9L, TargetType.BUILD, 1L).targetUrl()).isEqualTo("/");
    }
}

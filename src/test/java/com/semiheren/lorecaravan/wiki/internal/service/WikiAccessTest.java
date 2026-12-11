package com.semiheren.lorecaravan.wiki.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WikiAccessTest {

    private static final GameSummary GAME = new GameSummary(3, "game", "Game", false);

    @Mock CatalogApi catalogApi;
    @Mock WikiPageRepository pageRepository;
    @Mock WikiRevisionRepository revisionRepository;

    private WikiAccess access;

    private static CurrentUser user(long id, String... roles) {
        Set<String> all = new HashSet<>(Set.of("USER"));
        all.addAll(Set.of(roles));
        return new CurrentUser(id, "u" + id, all);
    }

    @BeforeEach
    void setUp() {
        access = new WikiAccess(catalogApi, pageRepository, revisionRepository);
    }

    @ParameterizedTest
    @CsvSource({"USER,false,false", "EDITOR,true,false", "MODERATOR,true,true", "ADMIN,true,true",
            "DEVELOPER,false,false"})
    void rolYetkileri(String role, boolean reviewer, boolean moderator) {
        assertThat(WikiAccess.isReviewer(user(1, role))).isEqualTo(reviewer);
        assertThat(WikiAccess.isModerator(user(1, role))).isEqualTo(moderator);
    }

    @Test
    void anonimKullanici_yetkisizVeIdsi_eksiBir() {
        assertThat(WikiAccess.isReviewer(null)).isFalse();
        assertThat(WikiAccess.isModerator(null)).isFalse();
        assertThat(WikiAccess.viewerId(null)).isEqualTo(-1L);
        assertThat(WikiAccess.viewerId(user(42))).isEqualTo(42L);
    }

    @Test
    void yayindaOlmayanOyun_404() {
        when(catalogApi.findPublishedGame("draft")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.requireGame("draft")).isInstanceOf(NotFoundException.class);
    }

    private WikiPage page(PageStatus status) {
        WikiPage page = mock(WikiPage.class);
        when(page.getId()).thenReturn(5L);
        when(page.getStatus()).thenReturn(status);
        when(pageRepository.findByGameIdAndSlug(3L, "p")).thenReturn(Optional.of(page));
        return page;
    }

    @Test
    void yayindaSayfa_herkeseAcik() {
        WikiPage page = page(PageStatus.PUBLISHED);

        assertThat(access.requireVisiblePage(GAME, "p", null)).isSameAs(page);
    }

    @Test
    void silinmisSayfa_reviewerIcinBile404() {
        page(PageStatus.DELETED);

        assertThatThrownBy(() -> access.requireVisiblePage(GAME, "p", user(1, "ADMIN")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void olmayanSayfa_404() {
        assertThatThrownBy(() -> access.requireVisiblePage(GAME, "nope", null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void bekleyenSayfa_yazarVeReviewerGorur_digerleri404() {
        page(PageStatus.PENDING);
        when(revisionRepository.existsByPageIdAndAuthorId(5L, 10L)).thenReturn(true);

        assertThat(access.requireVisiblePage(GAME, "p", user(10))).isNotNull();
        assertThat(access.requireVisiblePage(GAME, "p", user(1, "EDITOR"))).isNotNull();
        assertThatThrownBy(() -> access.requireVisiblePage(GAME, "p", user(11))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> access.requireVisiblePage(GAME, "p", null)).isInstanceOf(NotFoundException.class);
    }

    private WikiRevision revision(RevisionStatus status, Long authorId) {
        WikiRevision revision = mock(WikiRevision.class);
        when(revision.getStatus()).thenReturn(status);
        when(revision.getAuthorId()).thenReturn(authorId);
        return revision;
    }

    @Test
    void onayliRevizyon_herkeseAcik() {
        assertThat(access.canSee(revision(RevisionStatus.APPROVED, 10L), null)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = RevisionStatus.class, names = {"PENDING", "REJECTED"})
    void bekleyenVeReddedilen_yalnizYazarVeReviewer(RevisionStatus status) {
        WikiRevision revision = revision(status, 10L);

        assertThat(access.canSee(revision, null)).isFalse();
        assertThat(access.canSee(revision, user(11))).isFalse();
        assertThat(access.canSee(revision, user(10))).isTrue();
        assertThat(access.canSee(revision, user(11, "EDITOR"))).isTrue();
    }

    @Test
    void yazariSilinmisBekleyenRevizyon_siradanKullaniciGormez() {
        assertThat(access.canSee(revision(RevisionStatus.PENDING, null), user(10))).isFalse();
    }

    @Test
    void baskaSayfaninRevizyonu_404() {
        WikiPage page = page(PageStatus.PUBLISHED);
        when(revisionRepository.findByIdAndPageId(9L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> access.requireVisibleRevision(page, 9L, user(1, "ADMIN")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void gorunmeyenRevizyon_404() {
        WikiPage page = page(PageStatus.PUBLISHED);
        WikiRevision hidden = revision(RevisionStatus.PENDING, 10L);
        when(revisionRepository.findByIdAndPageId(9L, 5L)).thenReturn(Optional.of(hidden));

        assertThatThrownBy(() -> access.requireVisibleRevision(page, 9L, user(11)))
                .isInstanceOf(NotFoundException.class);
    }
}

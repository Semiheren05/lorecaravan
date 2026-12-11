package com.semiheren.lorecaravan.wiki.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.WikiRevisionReviewed;
import com.semiheren.lorecaravan.wiki.internal.dto.RejectRevisionForm;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RejectReason;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WikiReviewServiceTest {

    private static final long REVISION = 100L;
    private static final long PAGE = 7L;

    @Mock WikiPageRepository pageRepository;
    @Mock WikiRevisionRepository revisionRepository;
    @Mock CatalogApi catalogApi;
    @Mock AccountApi accountApi;
    @Mock WikiRenderService renderService;
    @Mock DiffService diffService;
    @Mock WikiPublisher publisher;
    @Mock ApplicationEventPublisher events;

    private WikiReviewService service;
    private WikiPage page;
    private WikiRevision revision;

    private final CurrentUser editor = new CurrentUser(1, "editor", Set.of("USER", "EDITOR"));
    private final CurrentUser member = new CurrentUser(2, "member", Set.of("USER"));

    @BeforeEach
    void setUp() {
        service = new WikiReviewService(pageRepository, revisionRepository, catalogApi, accountApi, renderService,
                diffService, publisher, events);
        page = mock(WikiPage.class);
        when(page.getId()).thenReturn(PAGE);
        when(page.getGameId()).thenReturn(3L);
        when(page.getSlug()).thenReturn("hero");
        when(page.getStatus()).thenReturn(PageStatus.PUBLISHED);
        revision = mock(WikiRevision.class);
        when(revision.getPageId()).thenReturn(PAGE);
        when(revision.getAuthorId()).thenReturn(50L);
        when(revision.getTitle()).thenReturn("Hero");
        when(revision.getStatus()).thenReturn(RevisionStatus.PENDING);
        when(revision.getVersion()).thenReturn(0);
        when(revisionRepository.findPageId(REVISION)).thenReturn(Optional.of(PAGE));
        when(revisionRepository.findById(REVISION)).thenReturn(Optional.of(revision));
        when(pageRepository.findById(PAGE)).thenReturn(Optional.of(page));
        when(pageRepository.findByIdForUpdate(PAGE)).thenReturn(Optional.of(page));
        when(catalogApi.findPublishedGame(3L)).thenReturn(Optional.of(new GameSummary(3, "game", "Game", false)));
        when(revisionRepository.approveIfPending(anyLong(), anyInt(), anyLong(), any())).thenReturn(1);
        when(revisionRepository.rejectIfPending(anyLong(), anyInt(), anyLong(), any(), any(), any())).thenReturn(1);
    }

    private static RejectRevisionForm reject(String reason, String note) {
        return new RejectRevisionForm(reason, note);
    }

    // ---- approve

    @Test
    void onayla_yayinlaVeOlayYayinlar() {
        service.approve(editor, REVISION, 0);

        verify(publisher).publish(page, revision, true);
        ArgumentCaptor<WikiRevisionReviewed> event = ArgumentCaptor.forClass(WikiRevisionReviewed.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().approved()).isTrue();
        assertThat(event.getValue().authorId()).isEqualTo(50L);
        assertThat(event.getValue().reviewerId()).isEqualTo(1L);
        assertThat(event.getValue().pageUrl()).isEqualTo("/games/game/wiki/hero");
        assertThat(event.getValue().rejectReason()).isNull();
    }

    @Test
    void kendiRevizyonunuOnaylama_forbidden() {
        when(revision.getAuthorId()).thenReturn(1L);

        assertThatThrownBy(() -> service.approve(editor, REVISION, 0)).isInstanceOf(ForbiddenException.class);

        verify(revisionRepository, never()).approveIfPending(anyLong(), anyInt(), anyLong(), any());
        verify(publisher, never()).publish(any(), any(), anyBoolean());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void yazariSilinmisRevizyon_onaylanabilir() {
        when(revision.getAuthorId()).thenReturn(null);

        service.approve(editor, REVISION, 0);

        verify(publisher).publish(page, revision, true);
    }

    @Test
    void uyeOnaylayamaz_reddedemez_kuyrugaBakamaz() {
        assertThatThrownBy(() -> service.approve(member, REVISION, 0)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reject(member, REVISION, reject("OTHER", null), 0))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.queue(member, null, null)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.review(member, REVISION)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.approve(null, REVISION, 0)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void ikinciOnay_yarisKaybedildi_reviewedHatasi_yayinVeOlayYok() {
        when(revisionRepository.approveIfPending(anyLong(), anyInt(), anyLong(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.approve(editor, REVISION, 0)).isInstanceOf(WikiException.class)
                .extracting(e -> ((WikiException) e).getMessageKey()).isEqualTo("wiki.error.reviewed");

        verify(publisher, never()).publish(any(), any(), anyBoolean());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void silinmisSayfayaOnay_wikiException() {
        when(page.getStatus()).thenReturn(PageStatus.DELETED);

        assertThatThrownBy(() -> service.approve(editor, REVISION, 0)).isInstanceOf(WikiException.class)
                .extracting(e -> ((WikiException) e).getMessageKey()).isEqualTo("wiki.error.page.deleted");
    }

    @Test
    void olmayanRevizyon_404() {
        assertThatThrownBy(() -> service.approve(editor, 999L, 0)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.reject(editor, 999L, reject("OTHER", null), 0))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void yayindaOlmayanOyun_onay404() {
        when(catalogApi.findPublishedGame(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.approve(editor, REVISION, 0)).isInstanceOf(NotFoundException.class);
    }

    // ---- reject

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "copied_content", "FOO", "COPIED_CONTENT;"})
    void redGerekcesiZorunluVeGecerli_degilse400(String reason) {
        assertThatThrownBy(() -> service.reject(editor, REVISION, reject(reason, null), 0))
                .isInstanceOf(BadRequestException.class);

        verify(revisionRepository, never()).rejectIfPending(anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    @Test
    void yeniSayfaIlkRevizyonuReddedilirse_sayfaSilinir() {
        when(page.getStatus()).thenReturn(PageStatus.PENDING);

        service.reject(editor, REVISION, reject("COPIED_CONTENT", " copied from wiki "), 0);

        verify(publisher).takeDown(page, 1L);
        verify(revisionRepository).rejectIfPending(eq(REVISION), eq(0), eq(1L), eq(RejectReason.COPIED_CONTENT),
                eq("copied from wiki"), any(Instant.class));
        ArgumentCaptor<WikiRevisionReviewed> event = ArgumentCaptor.forClass(WikiRevisionReviewed.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().approved()).isFalse();
        assertThat(event.getValue().rejectReason()).isEqualTo("COPIED_CONTENT");
        assertThat(event.getValue().reviewNote()).isEqualTo("copied from wiki");
    }

    @Test
    void yayindakiSayfaDuzenlemesiReddedilirse_sayfaSilinmez_notBosIseNull() {
        service.reject(editor, REVISION, reject("LOW_QUALITY", "   "), 0);

        verify(publisher, never()).takeDown(any(), any());
        verify(revisionRepository).rejectIfPending(eq(REVISION), eq(0), eq(1L), eq(RejectReason.LOW_QUALITY), isNull(),
                any(Instant.class));
    }

    @Test
    void redYarisKaybedildi_reviewedHatasiVeSayfaSilinmez() {
        when(page.getStatus()).thenReturn(PageStatus.PENDING);
        when(revisionRepository.rejectIfPending(anyLong(), anyInt(), anyLong(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.reject(editor, REVISION, reject("VANDALISM", null), 0))
                .isInstanceOf(WikiException.class);

        verify(publisher, never()).takeDown(any(), any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    // ---- version of the revision the reviewer saw

    @Test
    void bayatVersionIleOnay_changedHatasi_yayinVeGuncellemeYok() {
        when(revision.getVersion()).thenReturn(3);

        assertThatThrownBy(() -> service.approve(editor, REVISION, 2)).isInstanceOf(WikiException.class)
                .extracting(e -> ((WikiException) e).getMessageKey()).isEqualTo("wiki.error.changed");
        assertThatThrownBy(() -> service.approve(editor, REVISION, null)).isInstanceOf(WikiException.class);

        verify(revisionRepository, never()).approveIfPending(anyLong(), anyInt(), anyLong(), any());
        verify(publisher, never()).publish(any(), any(), anyBoolean());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void guncelVersionIleOnay_versionSorguyaGider() {
        when(revision.getVersion()).thenReturn(3);

        service.approve(editor, REVISION, 3);

        verify(revisionRepository).approveIfPending(eq(REVISION), eq(3), eq(1L), any(Instant.class));
        verify(publisher).publish(page, revision, true);
    }

    @Test
    void bayatVersionIleRed_changedHatasi() {
        when(revision.getVersion()).thenReturn(1);

        assertThatThrownBy(() -> service.reject(editor, REVISION, reject("OTHER", null), 0))
                .isInstanceOf(WikiException.class)
                .extracting(e -> ((WikiException) e).getMessageKey()).isEqualTo("wiki.error.changed");

        verify(revisionRepository, never()).rejectIfPending(anyLong(), anyInt(), anyLong(), any(), any(), any());
    }

    // ---- locked pages

    @Test
    void kilitliSayfada_editorOnaylayamazReddedemez_moderatorYapar() {
        when(page.isLocked()).thenReturn(true);
        CurrentUser moderator = new CurrentUser(4, "mod", Set.of("USER", "MODERATOR"));

        assertThatThrownBy(() -> service.approve(editor, REVISION, 0)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.reject(editor, REVISION, reject("OTHER", null), 0))
                .isInstanceOf(ForbiddenException.class);
        verify(publisher, never()).publish(any(), any(), anyBoolean());

        service.approve(moderator, REVISION, 0);
        verify(publisher).publish(page, revision, true);
        service.reject(moderator, REVISION, reject("OTHER", null), 0);
        verify(revisionRepository).rejectIfPending(eq(REVISION), eq(0), eq(4L), eq(RejectReason.OTHER), isNull(),
                any(Instant.class));
    }
}

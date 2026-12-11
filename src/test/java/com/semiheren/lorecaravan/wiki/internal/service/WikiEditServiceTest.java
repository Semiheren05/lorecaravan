package com.semiheren.lorecaravan.wiki.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.GameSummary;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.internal.dto.SubmitResult;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiEditForm;
import com.semiheren.lorecaravan.wiki.internal.entity.PageStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.RevisionStatus;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiPage;
import com.semiheren.lorecaravan.wiki.internal.entity.WikiRevision;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiValidationException;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiRevisionRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WikiEditServiceTest {

    private static final GameSummary GAME = new GameSummary(3, "game", "Game", false);

    @Mock WikiPageRepository pageRepository;
    @Mock WikiRevisionRepository revisionRepository;
    @Mock WikiAccess access;
    @Mock WikiPublisher publisher;

    private WikiEditService service;
    private WikiPage page;
    private WikiRevision current;

    private final CurrentUser member = new CurrentUser(2, "member", Set.of("USER"));
    private final CurrentUser editor = new CurrentUser(1, "editor", Set.of("USER", "EDITOR"));
    private final CurrentUser moderator = new CurrentUser(4, "mod", Set.of("USER", "MODERATOR"));

    @BeforeEach
    void setUp() {
        service = new WikiEditService(pageRepository, revisionRepository, access, publisher);
        when(access.requireGame("game")).thenReturn(GAME);
        when(pageRepository.saveAndFlush(any(WikiPage.class))).thenAnswer(i -> i.getArgument(0));
        when(revisionRepository.save(any(WikiRevision.class))).thenAnswer(i -> i.getArgument(0));
        when(revisionRepository.replacePending(anyLong(), anyLong(), any(), any(), any())).thenReturn(1);

        page = mock(WikiPage.class);
        when(page.getId()).thenReturn(5L);
        when(page.getSlug()).thenReturn("hero");
        when(page.getTitle()).thenReturn("Hero");
        when(page.getStatus()).thenReturn(PageStatus.PUBLISHED);
        when(page.getCurrentRevisionId()).thenReturn(10L);
        current = mock(WikiRevision.class);
        when(current.getId()).thenReturn(10L);
        when(current.getTitle()).thenReturn("Hero");
        when(current.getContentMd()).thenReturn("old text");
        when(current.getStatus()).thenReturn(RevisionStatus.APPROVED);
        when(revisionRepository.findById(10L)).thenReturn(Optional.of(current));
        when(pageRepository.findByGameAndSlugForUpdate(3L, "hero")).thenReturn(Optional.of(page));
        when(access.isVisible(any(WikiPage.class), any())).thenReturn(true);
    }

    private static WikiEditForm form(String title, String content) {
        WikiEditForm form = new WikiEditForm();
        form.setTitle(title);
        form.setContentMd(content);
        form.setLicenseAccepted(true);
        return form;
    }

    private static String errorKey(Throwable t, String field) {
        return ((WikiValidationException) t).getErrors().get(field);
    }

    private WikiRevision pendingOf(long id, long authorId) {
        WikiRevision pending = mock(WikiRevision.class);
        when(pending.getId()).thenReturn(id);
        when(pending.getAuthorId()).thenReturn(authorId);
        when(revisionRepository.findFirstByPageIdAndAuthorIdAndStatusOrderByIdDesc(5L, authorId,
                RevisionStatus.PENDING)).thenReturn(Optional.of(pending));
        return pending;
    }

    // ---- create

    @Test
    void uyeYeniSayfa_pendingOlurYayinlanmaz() {
        SubmitResult result = service.create("game", member, form("New Hero", "text"));

        assertThat(result.published()).isFalse();
        assertThat(result.pageUrl()).isEqualTo("/games/game/wiki/new-hero");
        ArgumentCaptor<WikiPage> saved = ArgumentCaptor.forClass(WikiPage.class);
        verify(pageRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(PageStatus.PENDING);
        verify(publisher, never()).publish(any(), any(), anyBoolean());
        verify(revisionRepository).lockUser(2L);
    }

    @Test
    void editorYeniSayfa_dogrudanYayinlanirItibarVerilmez() {
        SubmitResult result = service.create("game", editor, form("New Hero", "text"));

        assertThat(result.published()).isTrue();
        ArgumentCaptor<WikiRevision> saved = ArgumentCaptor.forClass(WikiRevision.class);
        verify(revisionRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(RevisionStatus.APPROVED);
        verify(publisher).publish(any(WikiPage.class), eq(saved.getValue()), eq(false));
        verify(revisionRepository, never()).lockUser(anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {"new", "New", "PREVIEW", "category", " Category ", "???", "   ", ""})
    void rezerveVeGecersizBaslik_titleHatasi(String title) {
        assertThatThrownBy(() -> service.create("game", member, form(title, "x")))
                .isInstanceOf(WikiValidationException.class)
                .satisfies(e -> assertThat(errorKey(e, "title")).isEqualTo("validation.wiki.title.invalid"));

        verify(pageRepository, never()).saveAndFlush(any());
    }

    @Test
    void yayindaVarOlanBaslik_existsHatasi() {
        WikiPage existing = mock(WikiPage.class);
        when(existing.getStatus()).thenReturn(PageStatus.PUBLISHED);
        when(pageRepository.findByGameAndSlugForUpdate(3L, "taken")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create("game", member, form("Taken", "x")))
                .satisfies(e -> assertThat(errorKey(e, "title")).isEqualTo("validation.wiki.title.exists"));
    }

    @Test
    void bekleyenSayfaBasligi_pendingHatasi() {
        WikiPage existing = mock(WikiPage.class);
        when(existing.getStatus()).thenReturn(PageStatus.PENDING);
        when(pageRepository.findByGameAndSlugForUpdate(3L, "waiting")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create("game", member, form("Waiting", "x")))
                .satisfies(e -> assertThat(errorKey(e, "title")).isEqualTo("validation.wiki.title.pending"));
    }

    @Test
    void silinmisSlugIcinYeniSatirAcilir_eskiSatirDegismez() {
        // the lookup skips deleted pages, so a deleted page of the slug is not found and a new row is inserted
        when(pageRepository.findByGameAndSlugForUpdate(3L, "gone")).thenReturn(Optional.empty());

        service.create("game", member, form("Gone", "x"));

        ArgumentCaptor<WikiPage> created = ArgumentCaptor.forClass(WikiPage.class);
        verify(pageRepository).saveAndFlush(created.capture());
        assertThat(created.getValue().getSlug()).isEqualTo("gone");
        assertThat(created.getValue().getStatus()).isEqualTo(PageStatus.PENDING);
    }

    @Test
    void yerindeGuncellemeSiniri_60_dolunca_reddedilir() {
        WikiRevision pending = pendingOf(77L, 2L);
        when(revisionRepository.findFirstByPageIdAndAuthorIdAndStatusOrderByIdDesc(5L, 2L, RevisionStatus.PENDING))
                .thenReturn(Optional.of(pending));
        when(revisionRepository.countReplacementsSince(eq(2L), any(Instant.class)))
                .thenReturn((long) WikiEditService.MAX_REPLACEMENTS_PER_DAY - 1);
        service.edit("game", "hero", member, form("Hero", "first change"));
        verify(revisionRepository).logReplacement(2L);

        when(revisionRepository.countReplacementsSince(eq(2L), any(Instant.class)))
                .thenReturn((long) WikiEditService.MAX_REPLACEMENTS_PER_DAY);
        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "second change")))
                .satisfies(e -> assertThat(errorKey(e, "contentMd")).isEqualTo("validation.wiki.limit"));
    }

    @Test
    void baskasininBekleyenSayfasinaDuzenleme_gorunmezOlduguIcin404() {
        when(page.getStatus()).thenReturn(PageStatus.PENDING);
        when(access.isVisible(page, member)).thenReturn(false);

        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "x")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void spamSiniri_29BekleyenOlursaIzinVerilir_30daReddedilir() {
        when(revisionRepository.countByAuthorIdAndStatusAndCreatedAtAfter(eq(2L), eq(RevisionStatus.PENDING),
                any(Instant.class))).thenReturn(29L);
        assertThat(service.create("game", member, form("Ok One", "x")).published()).isFalse();

        when(revisionRepository.countByAuthorIdAndStatusAndCreatedAtAfter(eq(2L), eq(RevisionStatus.PENDING),
                any(Instant.class))).thenReturn((long) WikiEditService.MAX_PENDING_PER_DAY);
        assertThatThrownBy(() -> service.create("game", member, form("Ok Two", "x")))
                .satisfies(e -> assertThat(errorKey(e, "contentMd")).isEqualTo("validation.wiki.limit"));
    }

    @Test
    void spamSiniri_duzenlemedeDeGecerli() {
        when(revisionRepository.countByAuthorIdAndStatusAndCreatedAtAfter(anyLong(), any(), any())).thenReturn(30L);

        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "new text")))
                .isInstanceOf(WikiValidationException.class);
    }

    @Test
    void limitiReviewerIcinUygulanmaz() {
        when(revisionRepository.countByAuthorIdAndStatusAndCreatedAtAfter(anyLong(), any(), any())).thenReturn(99L);

        assertThat(service.create("game", editor, form("Fine", "x")).published()).isTrue();
    }

    // ---- edit

    @Test
    void uyeDuzenlemesi_yeniPendingRevizyon_sayfaDegismez() {
        SubmitResult result = service.edit("game", "hero", member, form("Hero", "new text"));

        assertThat(result.published()).isFalse();
        ArgumentCaptor<WikiRevision> saved = ArgumentCaptor.forClass(WikiRevision.class);
        verify(revisionRepository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(RevisionStatus.PENDING);
        assertThat(saved.getValue().getBaseRevisionId()).isEqualTo(10L);
        verify(publisher, never()).publish(any(), any(), anyBoolean());
    }

    @Test
    void bekleyenDuzenlemeVarsa_yerindeDegistirilir_yeniRevizyonYok() {
        pendingOf(11L, 2L);

        service.edit("game", "hero", member, form("Hero", "second try"));

        verify(revisionRepository).replacePending(11L, 2L, "Hero", "second try", null);
        verify(revisionRepository, never()).save(any());
    }

    @Test
    void bekleyenDuzenlemeBuArada_incelendiyse_hata() {
        pendingOf(11L, 2L);
        when(revisionRepository.replacePending(anyLong(), anyLong(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "second try")))
                .satisfies(e -> assertThat(errorKey(e, "contentMd")).isEqualTo("validation.wiki.pending.reviewed"));
    }

    @Test
    void icerikDegismediyse_unchangedHatasi_satirSonuBosluklariSayilmaz() {
        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "old text  \r\n")))
                .satisfies(e -> assertThat(errorKey(e, "contentMd")).isEqualTo("validation.wiki.unchanged"));
        assertThatThrownBy(() -> service.edit("game", "hero", editor, form("  Hero ", "old text")))
                .isInstanceOf(WikiValidationException.class);
    }

    @Test
    void sadeceBaslikDegisirse_degisiklikSayilir() {
        assertThat(service.edit("game", "hero", editor, form("Hero Renamed", "old text")).published()).isTrue();
    }

    @Test
    void bosBaslik_requiredHatasi() {
        assertThatThrownBy(() -> service.edit("game", "hero", member, form("   ", "x")))
                .satisfies(e -> assertThat(errorKey(e, "title")).isEqualTo("validation.required"));
    }

    @Test
    void kilitliSayfa_uyeVeEditorForbidden_moderatorDuzenler() {
        when(page.isLocked()).thenReturn(true);

        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "x")))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.edit("game", "hero", editor, form("Hero", "x")))
                .isInstanceOf(ForbiddenException.class);
        assertThat(service.edit("game", "hero", moderator, form("Hero", "x")).published()).isTrue();
    }

    @Test
    void kilitliSayfa_revertEditorIcinForbidden() {
        when(page.isLocked()).thenReturn(true);

        assertThatThrownBy(() -> service.revert("game", "hero", 9L, editor)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void reviewerEskiBaseIle_cakismaHatasi() {
        WikiEditForm form = form("Hero", "changed");
        form.setBaseRevisionId(9L);

        assertThatThrownBy(() -> service.edit("game", "hero", editor, form))
                .satisfies(e -> assertThat(errorKey(e, "contentMd")).isEqualTo("validation.wiki.conflict"));
        verify(revisionRepository, never()).save(any());
    }

    @Test
    void reviewerGuncelBaseIle_veBaseYokken_yayinlar() {
        WikiEditForm same = form("Hero", "changed");
        same.setBaseRevisionId(10L);

        assertThat(service.edit("game", "hero", editor, same).published()).isTrue();
        assertThat(service.edit("game", "hero", editor, form("Hero", "changed again")).published()).isTrue();
    }

    @Test
    void uyeEskiOnayliBaseGonderirse_oBaseKullanilir() {
        WikiRevision older = mock(WikiRevision.class);
        when(older.getId()).thenReturn(8L);
        when(older.getStatus()).thenReturn(RevisionStatus.APPROVED);
        when(revisionRepository.findByIdAndPageId(8L, 5L)).thenReturn(Optional.of(older));
        WikiEditForm form = form("Hero", "changed");
        form.setBaseRevisionId(8L);

        service.edit("game", "hero", member, form);

        ArgumentCaptor<WikiRevision> saved = ArgumentCaptor.forClass(WikiRevision.class);
        verify(revisionRepository).save(saved.capture());
        assertThat(saved.getValue().getBaseRevisionId()).isEqualTo(8L);
    }

    @Test
    void uyeBaskaSayfaninRevizyonunuBaseVerirse_guncelRevizyonaDuser() {
        WikiEditForm form = form("Hero", "changed");
        form.setBaseRevisionId(777L);

        service.edit("game", "hero", member, form);

        ArgumentCaptor<WikiRevision> saved = ArgumentCaptor.forClass(WikiRevision.class);
        verify(revisionRepository).save(saved.capture());
        assertThat(saved.getValue().getBaseRevisionId()).isEqualTo(10L);
    }

    @Test
    void bekleyenYeniSayfa_yalnizYazariDuzenler() {
        when(page.getStatus()).thenReturn(PageStatus.PENDING);

        assertThatThrownBy(() -> service.edit("game", "hero", editor, form("Hero", "x")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void bekleyenYeniSayfa_yazariYerindeDuzenler() {
        when(page.getStatus()).thenReturn(PageStatus.PENDING);
        pendingOf(11L, 2L);

        SubmitResult result = service.edit("game", "hero", member, form("Hero", "reworked"));

        assertThat(result.published()).isFalse();
        verify(revisionRepository).replacePending(11L, 2L, "Hero", "reworked", null);
    }

    @Test
    void olmayanVeSilinmisSayfa_404() {
        when(page.getStatus()).thenReturn(PageStatus.DELETED);

        assertThatThrownBy(() -> service.edit("game", "hero", member, form("Hero", "x")))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.edit("game", "missing", member, form("Hero", "x")))
                .isInstanceOf(NotFoundException.class);
    }

    // ---- revert / lock / delete

    @Test
    void revert_uyeForbidden() {
        assertThatThrownBy(() -> service.revert("game", "hero", 9L, member)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void revert_eskiOnayliRevizyon_yeniOnayliRevizyonOlusturur_itibarsiz() {
        WikiRevision old = mock(WikiRevision.class);
        when(old.getId()).thenReturn(9L);
        when(old.getTitle()).thenReturn("Hero");
        when(old.getContentMd()).thenReturn("older text");
        when(old.getStatus()).thenReturn(RevisionStatus.APPROVED);
        when(revisionRepository.findByIdAndPageId(9L, 5L)).thenReturn(Optional.of(old));

        SubmitResult result = service.revert("game", "hero", 9L, editor);

        assertThat(result.published()).isTrue();
        ArgumentCaptor<WikiRevision> saved = ArgumentCaptor.forClass(WikiRevision.class);
        verify(revisionRepository).save(saved.capture());
        assertThat(saved.getValue().getContentMd()).isEqualTo("older text");
        assertThat(saved.getValue().getSummary()).isEqualTo("Reverted to revision #9");
        verify(publisher).publish(eq(page), eq(saved.getValue()), eq(false));
    }

    @Test
    void revert_onaylanmamisRevizyon_400() {
        WikiRevision rejected = mock(WikiRevision.class);
        when(rejected.getStatus()).thenReturn(RevisionStatus.REJECTED);
        when(revisionRepository.findByIdAndPageId(9L, 5L)).thenReturn(Optional.of(rejected));

        assertThatThrownBy(() -> service.revert("game", "hero", 9L, editor)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void revert_baskaSayfaninRevizyonu_404() {
        assertThatThrownBy(() -> service.revert("game", "hero", 9L, editor)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void revert_zatenGecerliIcerik_wikiException() {
        WikiRevision same = mock(WikiRevision.class);
        when(same.getTitle()).thenReturn("Hero");
        when(same.getContentMd()).thenReturn("old text");
        when(same.getStatus()).thenReturn(RevisionStatus.APPROVED);
        when(revisionRepository.findByIdAndPageId(9L, 5L)).thenReturn(Optional.of(same));

        assertThatThrownBy(() -> service.revert("game", "hero", 9L, editor)).isInstanceOf(WikiException.class);
    }

    @Test
    void kilitleSilKaldir_yalnizModeratorVeAdmin() {
        assertThatThrownBy(() -> service.setLocked("game", "hero", true, member))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.setLocked("game", "hero", true, editor))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete("game", "hero", editor)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.delete("game", "hero", null)).isInstanceOf(ForbiddenException.class);

        service.setLocked("game", "hero", true, moderator);
        verify(page).setLocked(true);
        assertThat(service.delete("game", "hero", new CurrentUser(9, "adm", Set.of("USER", "ADMIN"))))
                .isEqualTo("/games/game/wiki");
        verify(publisher).takeDown(page, 9L);
    }

    // ---- helpers

    @Test
    void baslikVeIcerikNormallestirme() {
        assertThat(WikiEditService.normalizeTitle("  a   b \t c ")).isEqualTo("a b c");
        assertThat(WikiEditService.normalizeTitle(null)).isEmpty();
        assertThat(WikiEditService.normalizeContent("a\r\nb\rc  \n\n")).isEqualTo("a\nb\nc");
        assertThat(WikiEditService.normalizeContent(null)).isEmpty();
        assertThat(WikiEditService.normalizeContent("  lead stays")).isEqualTo("  lead stays");
    }

    @Test
    void rezerveSlugKumesi_ucRotayiKapsar() {
        assertThat(WikiEditService.RESERVED_SLUGS).containsExactlyInAnyOrder("new", "preview", "category");
    }
}

package com.semiheren.lorecaravan.engagement.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetResolver;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentRef;
import com.semiheren.lorecaravan.engagement.internal.entity.Comment;
import com.semiheren.lorecaravan.engagement.internal.entity.CommentStatus;
import com.semiheren.lorecaravan.engagement.internal.exception.EngagementException;
import com.semiheren.lorecaravan.engagement.internal.repository.CommentRepository;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    private static final long TARGET = 7L;

    @Mock CommentRepository commentRepository;
    @Mock AccountApi accountApi;
    @Mock TargetResolver resolver;

    CommentService service;
    final CurrentUser author = new CurrentUser(1L, "yazar", Set.of("USER"));
    final CurrentUser other = new CurrentUser(2L, "baska", Set.of("USER"));
    final CurrentUser moderator = new CurrentUser(3L, "mod", Set.of("USER", "MODERATOR"));
    final CurrentUser admin = new CurrentUser(4L, "adm", Set.of("USER", "ADMIN"));

    @BeforeEach
    void setUp() {
        service = new CommentService(commentRepository, new TargetRegistry(java.util.List.of(resolver)), accountApi,
                new MarkdownRenderer());
    }

    private void targetVisible() {
        when(resolver.supports(TargetType.BUILD)).thenReturn(true);
        when(resolver.resolve(TARGET)).thenReturn(Optional.of(
                new TargetInfo(TargetType.BUILD, TARGET, 99L, 1L, true, "/games/g/builds/7-x", "T")));
    }

    private Comment comment(long id, Long authorId, Long parentId, CommentStatus status) {
        Comment c = new Comment(TargetType.BUILD, TARGET, authorId, parentId, "govde");
        ReflectionTestUtils.setField(c, "id", id);
        ReflectionTestUtils.setField(c, "status", status);
        when(commentRepository.findById(id)).thenReturn(Optional.of(c));
        return c;
    }

    private Comment savedComment() {
        ArgumentCaptor<Comment> captor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(captor.capture());
        return captor.getValue();
    }

    // ---- post

    @Test
    void yorumEkle_govdeKirpilirVeKaydedilir() {
        targetVisible();
        when(commentRepository.save(any(Comment.class))).thenAnswer(i -> i.getArgument(0));

        CommentRef ref = service.post(author, TargetType.BUILD, TARGET, "  merhaba  ", null);

        Comment saved = savedComment();
        assertThat(saved.getBody()).isEqualTo("merhaba");
        assertThat(saved.getAuthorId()).isEqualTo(1L);
        assertThat(saved.getParentId()).isNull();
        assertThat(ref.targetUrl()).isEqualTo("/games/g/builds/7-x");
    }

    @Test
    void bosYorum_emptyBodyFirlatirVeKaydetmez() {
        targetVisible();

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, "   ", null))
                .isInstanceOfSatisfying(EngagementException.class,
                        e -> assertThat(e.getReason()).isEqualTo(EngagementException.Reason.EMPTY_BODY));
        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, null, null))
                .isInstanceOf(EngagementException.class);

        verify(commentRepository, never()).save(any());
    }

    @Test
    void tamBesBinKarakter_kabulEdilir() {
        targetVisible();
        when(commentRepository.save(any(Comment.class))).thenAnswer(i -> i.getArgument(0));

        service.post(author, TargetType.BUILD, TARGET, "a".repeat(CommentService.MAX_BODY), null);

        assertThat(savedComment().getBody()).hasSize(5000);
    }

    @Test
    void besBinBirKarakter_bodyTooLongFirlatir() {
        targetVisible();

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET,
                "a".repeat(CommentService.MAX_BODY + 1), null))
                .isInstanceOfSatisfying(EngagementException.class,
                        e -> assertThat(e.getReason()).isEqualTo(EngagementException.Reason.BODY_TOO_LONG));
    }

    @Test
    void ustYorumaYanit_ustYorumaBaglanir() {
        targetVisible();
        comment(10L, 2L, null, CommentStatus.VISIBLE);
        when(commentRepository.save(any(Comment.class))).thenAnswer(i -> i.getArgument(0));

        service.post(author, TargetType.BUILD, TARGET, "yanit", "10");

        assertThat(savedComment().getParentId()).isEqualTo(10L);
    }

    @Test
    void yanitinYaniti_ustYorumaBaglanir() {
        targetVisible();
        comment(11L, 2L, 10L, CommentStatus.VISIBLE);
        when(commentRepository.save(any(Comment.class))).thenAnswer(i -> i.getArgument(0));

        service.post(author, TargetType.BUILD, TARGET, "yanitin yaniti", " 11 ");

        assertThat(savedComment().getParentId()).isEqualTo(10L);
    }

    @Test
    void olmayanUstYorum_notFoundFirlatir() {
        targetVisible();
        when(commentRepository.findById(55L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, "x", "55"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void baskaHedefinYorumunaYanit_notFoundFirlatir() {
        targetVisible();
        Comment foreign = new Comment(TargetType.BUILD, TARGET + 1, 2L, null, "x");
        ReflectionTestUtils.setField(foreign, "id", 12L);
        when(commentRepository.findById(12L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, "x", "12"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void gizlenmisUstYorum_notFoundFirlatir() {
        targetVisible();
        comment(13L, 2L, null, CommentStatus.HIDDEN);

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, "x", "13"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void bozukParentId_yoksayilirVeUstSeviyeYorumOlur() {
        targetVisible();
        when(commentRepository.save(any(Comment.class))).thenAnswer(i -> i.getArgument(0));

        service.post(author, TargetType.BUILD, TARGET, "x", "abc");

        assertThat(savedComment().getParentId()).isNull();
    }

    @Test
    void gorunmezHedefeYorum_notFoundFirlatir() {
        when(resolver.supports(TargetType.BUILD)).thenReturn(true);
        when(resolver.resolve(TARGET)).thenReturn(Optional.of(
                new TargetInfo(TargetType.BUILD, TARGET, 99L, 1L, false, "/x", "T")));

        assertThatThrownBy(() -> service.post(author, TargetType.BUILD, TARGET, "x", null))
                .isInstanceOf(NotFoundException.class);

        verify(commentRepository, never()).save(any());
    }

    // ---- edit

    @Test
    void yazar_yorumunuDuzenleyebilir() {
        targetVisible();
        Comment c = comment(20L, 1L, null, CommentStatus.VISIBLE);

        service.edit(author, 20L, "  yeni  ");

        assertThat(c.getBody()).isEqualTo("yeni");
        assertThat(c.getEditedAt()).isNotNull();
    }

    @Test
    void baskasi_yorumuDuzenleyemez() {
        targetVisible();
        comment(20L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.edit(other, 20L, "yeni")).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void moderator_baskasininYorumunuDuzenleyemez() {
        targetVisible();
        comment(20L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.edit(moderator, 20L, "yeni")).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void yazarSilinmisHesapsa_kimseDuzenleyemez() {
        targetVisible();
        comment(20L, null, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.edit(author, 20L, "yeni")).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void duzenlemedeBosVeUzunGovde_reddedilirVeYorumDegismez() {
        targetVisible();
        Comment c = comment(20L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.edit(author, 20L, " ")).isInstanceOf(EngagementException.class);
        assertThatThrownBy(() -> service.edit(author, 20L, "a".repeat(5001)))
                .isInstanceOf(EngagementException.class);

        assertThat(c.getBody()).isEqualTo("govde");
        assertThat(c.getEditedAt()).isNull();
    }

    @Test
    void silinmisYorumuDuzenleme_notFoundFirlatir() {
        comment(20L, 1L, null, CommentStatus.DELETED);

        assertThatThrownBy(() -> service.edit(author, 20L, "yeni")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void olmayanYorumuDuzenleme_notFoundFirlatir() {
        when(commentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.edit(author, 404L, "yeni")).isInstanceOf(NotFoundException.class);
    }

    // ---- delete

    @Test
    void yazar_yorumunuSilebilir() {
        targetVisible();
        Comment c = comment(30L, 1L, null, CommentStatus.VISIBLE);

        service.delete(author, 30L);

        assertThat(c.getStatus()).isEqualTo(CommentStatus.DELETED);
    }

    @Test
    void moderatorVeAdmin_baskasininYorumunuSilebilir() {
        targetVisible();
        Comment c1 = comment(31L, 1L, null, CommentStatus.VISIBLE);
        Comment c2 = comment(32L, 1L, null, CommentStatus.VISIBLE);

        service.delete(moderator, 31L);
        service.delete(admin, 32L);

        assertThat(c1.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(c2.getStatus()).isEqualTo(CommentStatus.DELETED);
    }

    @Test
    void siradanKullanici_baskasininYorumunuSilemez() {
        Comment c = comment(33L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.delete(other, 33L)).isInstanceOf(ForbiddenException.class);

        assertThat(c.getStatus()).isEqualTo(CommentStatus.VISIBLE);
    }

    @Test
    void zatenSilinmisYorumuSilme_notFoundFirlatir() {
        comment(34L, 1L, null, CommentStatus.DELETED);

        assertThatThrownBy(() -> service.delete(author, 34L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void silmede_hedefUrlYoksaKokeDuser() {
        when(resolver.supports(TargetType.BUILD)).thenReturn(true);
        when(resolver.resolve(TARGET)).thenReturn(Optional.empty());
        comment(35L, 1L, null, CommentStatus.VISIBLE);

        assertThat(service.delete(moderator, 35L).targetUrl()).isEqualTo("/");
    }

    // ---- hedef gorunurlugu

    private void targetInvisible() {
        when(resolver.supports(TargetType.BUILD)).thenReturn(true);
        when(resolver.resolve(TARGET)).thenReturn(Optional.of(
                new TargetInfo(TargetType.BUILD, TARGET, 99L, 1L, false, "/games/g/builds/7-x", "T")));
    }

    @Test
    void gorunmezHedefteYorumDuzenleme_notFoundFirlatirVeYorumDegismez() {
        targetInvisible();
        Comment c = comment(40L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.edit(author, 40L, "yeni")).isInstanceOf(NotFoundException.class);

        assertThat(c.getBody()).isEqualTo("govde");
    }

    @Test
    void gorunmezHedefteYazarSilemez_notFoundFirlatir() {
        targetInvisible();
        Comment c = comment(41L, 1L, null, CommentStatus.VISIBLE);

        assertThatThrownBy(() -> service.delete(author, 41L)).isInstanceOf(NotFoundException.class);

        assertThat(c.getStatus()).isEqualTo(CommentStatus.VISIBLE);
    }

    @Test
    void gorunmezHedefteModeratorVeAdminSilebilir() {
        targetInvisible();
        Comment c1 = comment(42L, 1L, null, CommentStatus.VISIBLE);
        Comment c2 = comment(43L, 1L, null, CommentStatus.VISIBLE);

        service.delete(moderator, 42L);
        service.delete(admin, 43L);

        assertThat(c1.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(c2.getStatus()).isEqualTo(CommentStatus.DELETED);
    }
}

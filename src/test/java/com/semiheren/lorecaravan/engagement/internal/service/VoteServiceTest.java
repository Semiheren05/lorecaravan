package com.semiheren.lorecaravan.engagement.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.EngagementState;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.VoteChanged;
import com.semiheren.lorecaravan.engagement.VoteSummary;
import com.semiheren.lorecaravan.engagement.internal.dto.EngageResult;
import com.semiheren.lorecaravan.engagement.internal.entity.Vote;
import com.semiheren.lorecaravan.engagement.internal.entity.VoteId;
import com.semiheren.lorecaravan.engagement.internal.repository.VoteRepository;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

@ExtendWith(MockitoExtension.class)
class VoteServiceTest {

    private static final long VOTER = 10L;
    private static final long OWNER = 20L;
    private static final long TARGET = 5L;

    @Mock VoteRepository voteRepository;
    @Mock TargetRegistry registry;
    @Mock EngagementApi engagementApi;
    @Mock ApplicationEventPublisher events;

    VoteService service;

    @BeforeEach
    void setUp() {
        service = new VoteService(voteRepository, registry, engagementApi, events);
    }

    private TargetInfo visibleTarget(Long owner) {
        TargetInfo info = new TargetInfo(TargetType.BUILD, TARGET, owner, 1L, true, "/games/g/builds/5-x", "X");
        when(registry.requireVisible(TargetType.BUILD, TARGET)).thenReturn(info);
        return info;
    }

    private Vote existingVote(int value) {
        Vote vote = BeanUtils.instantiateClass(Vote.class);
        ReflectionTestUtils.setField(vote, "id", new VoteId(VOTER, TargetType.BUILD, TARGET));
        vote.setValue(value);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.of(vote));
        return vote;
    }

    private void stateReturned() {
        when(engagementApi.state(eq(VOTER), eq(TargetType.BUILD), eq(TARGET)))
                .thenReturn(new EngagementState(TargetType.BUILD, TARGET, VoteSummary.EMPTY, 0, false));
    }

    private int publishedDelta() {
        ArgumentCaptor<VoteChanged> captor = ArgumentCaptor.forClass(VoteChanged.class);
        verify(events).publishEvent(captor.capture());
        VoteChanged event = captor.getValue();
        assertThat(event.voterId()).isEqualTo(VOTER);
        assertThat(event.ownerUserId()).isEqualTo(OWNER);
        assertThat(event.id()).isEqualTo(TARGET);
        return event.delta();
    }

    @Test
    void oyYokken_arti1_delta1YayinlarVeSonucuDoner() {
        TargetInfo info = visibleTarget(OWNER);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.empty());
        when(voteRepository.insertIgnore(VOTER, "BUILD", TARGET, 1)).thenReturn(1);
        stateReturned();

        EngageResult result = service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        assertThat(publishedDelta()).isEqualTo(1);
        assertThat(result.targetUrl()).isEqualTo(info.url());
        assertThat(result.state()).isNotNull();
    }

    @Test
    void oyYokken_eksi1_deltaEksi1() {
        visibleTarget(OWNER);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.empty());
        when(voteRepository.insertIgnore(VOTER, "BUILD", TARGET, -1)).thenReturn(1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, -1);

        assertThat(publishedDelta()).isEqualTo(-1);
    }

    @Test
    void oyYokken_sifir_hicBirSeyYapmaz() {
        visibleTarget(OWNER);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.empty());
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 0);

        verify(voteRepository, never()).insertIgnore(anyLong(), any(), anyLong(), anyInt());
        verifyNoInteractions(events);
    }

    @Test
    void arti1iEksi1eCevirmek_deltaEksi2() {
        visibleTarget(OWNER);
        Vote vote = existingVote(1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, -1);

        assertThat(vote.getValue()).isEqualTo(-1);
        assertThat(publishedDelta()).isEqualTo(-2);
        verify(voteRepository, never()).delete(any());
    }

    @Test
    void eksi1iArti1eCevirmek_deltaArti2() {
        visibleTarget(OWNER);
        Vote vote = existingVote(-1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        assertThat(vote.getValue()).isEqualTo(1);
        assertThat(publishedDelta()).isEqualTo(2);
    }

    @Test
    void eksi1iSifirlamak_oyuSilerDeltaArti1() {
        visibleTarget(OWNER);
        Vote vote = existingVote(-1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 0);

        verify(voteRepository).delete(vote);
        assertThat(publishedDelta()).isEqualTo(1);
    }

    @Test
    void arti1iSifirlamak_oyuSilerDeltaEksi1() {
        visibleTarget(OWNER);
        Vote vote = existingVote(1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 0);

        verify(voteRepository).delete(vote);
        assertThat(publishedDelta()).isEqualTo(-1);
    }

    @Test
    void ayniDegeriTekrarlamak_oyuKaldirirDeltaEksi1() {
        visibleTarget(OWNER);
        Vote vote = existingVote(1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        verify(voteRepository).delete(vote);
        assertThat(publishedDelta()).isEqualTo(-1);
    }

    @Test
    void eksi1iTekrarlamak_oyuKaldirirDeltaArti1() {
        visibleTarget(OWNER);
        Vote vote = existingVote(-1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, -1);

        verify(voteRepository).delete(vote);
        assertThat(publishedDelta()).isEqualTo(1);
    }

    @Test
    void eszamanliInsertKaybedilirse_guncellemeYolunaDuser() {
        visibleTarget(OWNER);
        Vote vote = existingVote(-1); // ikinci sorguda satir bulunur
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET))
                .thenReturn(Optional.empty(), Optional.of(vote));
        when(voteRepository.insertIgnore(VOTER, "BUILD", TARGET, 1)).thenReturn(0);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        assertThat(vote.getValue()).isEqualTo(1);
        assertThat(publishedDelta()).isEqualTo(2);
    }

    @Test
    void eszamanliInsertKaybedilirken_ayniDegerGelirse_hicBirSeyYapmaz() {
        visibleTarget(OWNER);
        Vote vote = existingVote(1);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET))
                .thenReturn(Optional.empty(), Optional.of(vote));
        when(voteRepository.insertIgnore(VOTER, "BUILD", TARGET, 1)).thenReturn(0);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        assertThat(vote.getValue()).isEqualTo(1);
        verify(voteRepository, never()).delete(any());
        verifyNoInteractions(events);
    }

    @Test
    void sonucta_sahipOyVerebilirMi_hesaplanir() {
        visibleTarget(OWNER);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.empty());
        stateReturned();

        assertThat(service.vote(VOTER, TargetType.BUILD, TARGET, 0).canVote()).isTrue();
    }

    @Test
    void kendiIcerigineOy_ForbiddenFirlatir() {
        visibleTarget(VOTER);

        assertThatThrownBy(() -> service.vote(VOTER, TargetType.BUILD, TARGET, 1))
                .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(voteRepository, events);
    }

    @Test
    void sahibiOlmayanIcerige_oyVerilebilir() {
        visibleTarget(null);
        when(voteRepository.findForUpdate(VOTER, TargetType.BUILD, TARGET)).thenReturn(Optional.empty());
        when(voteRepository.insertIgnore(VOTER, "BUILD", TARGET, 1)).thenReturn(1);
        stateReturned();

        service.vote(VOTER, TargetType.BUILD, TARGET, 1);

        ArgumentCaptor<VoteChanged> captor = ArgumentCaptor.forClass(VoteChanged.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().ownerUserId()).isNull();
    }

    @Test
    void gorunmezHedef_notFoundFirlatir() {
        when(registry.requireVisible(TargetType.BUILD, TARGET)).thenThrow(new NotFoundException("x"));

        assertThatThrownBy(() -> service.vote(VOTER, TargetType.BUILD, TARGET, 1))
                .isInstanceOf(NotFoundException.class);

        verifyNoInteractions(voteRepository, events);
    }

    @ParameterizedTest
    @ValueSource(ints = {2, -2, 100, Integer.MAX_VALUE, Integer.MIN_VALUE})
    void gecersizDeger_badRequestFirlatirVeHedefeBakmaz(int value) {
        assertThatThrownBy(() -> service.vote(VOTER, TargetType.BUILD, TARGET, value))
                .isInstanceOf(BadRequestException.class);

        verifyNoInteractions(registry, voteRepository, events);
    }
}

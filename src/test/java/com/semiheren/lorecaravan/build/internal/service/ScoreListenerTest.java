package com.semiheren.lorecaravan.build.internal.service;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.build.internal.repository.RecipeRepository;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.VoteChanged;

@ExtendWith(MockitoExtension.class)
class ScoreListenerTest {

    @Mock BuildRepository buildRepository;
    @Mock RecipeRepository recipeRepository;
    @Mock AccountApi accountApi;

    ScoreListener listener;

    @BeforeEach
    void setUp() {
        listener = new ScoreListener(buildRepository, recipeRepository, accountApi);
    }

    @Test
    void buildOyu_skoruVeYazarItibariniGunceller() {
        when(buildRepository.addScore(5L, 2)).thenReturn(1);

        listener.onVoteChanged(new VoteChanged(TargetType.BUILD, 5L, 20L, 10L, 2));

        verify(buildRepository).addScore(5L, 2);
        verify(accountApi).adjustReputation(20L, 2);
        verifyNoInteractions(recipeRepository);
    }

    @Test
    void tarifOyu_tarifSkoruVeItibariGunceller() {
        when(recipeRepository.addScore(6L, -1)).thenReturn(1);

        listener.onVoteChanged(new VoteChanged(TargetType.RECIPE, 6L, 20L, 10L, -1));

        verify(recipeRepository).addScore(6L, -1);
        verify(accountApi).adjustReputation(20L, -1);
        verifyNoInteractions(buildRepository);
    }

    @Test
    void icerikArtikYoksa_itibarDegismez() {
        when(buildRepository.addScore(5L, 1)).thenReturn(0);

        listener.onVoteChanged(new VoteChanged(TargetType.BUILD, 5L, 20L, 10L, 1));

        verifyNoInteractions(accountApi);
    }

    @Test
    void yazarBilinmiyorsa_itibarDegismez() {
        when(buildRepository.addScore(5L, 1)).thenReturn(1);

        listener.onVoteChanged(new VoteChanged(TargetType.BUILD, 5L, null, 10L, 1));

        verifyNoInteractions(accountApi);
    }

    @Test
    void oyVerenYazarla_ayniysa_itibarDegismez() {
        when(buildRepository.addScore(5L, 1)).thenReturn(1);

        listener.onVoteChanged(new VoteChanged(TargetType.BUILD, 5L, 10L, 10L, 1));

        verifyNoInteractions(accountApi);
        verify(buildRepository).addScore(5L, 1);
        verifyNoMoreInteractions(buildRepository);
    }
}

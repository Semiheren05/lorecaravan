package com.semiheren.lorecaravan.build.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.build.internal.repository.RecipeRepository;
import com.semiheren.lorecaravan.engagement.VoteChanged;

/**
 * Keeps the denormalized score of builds and recipes and the author's reputation in step with votes. Runs
 * synchronously in the transaction of the vote, so score and vote can never disagree.
 */
@Component
public class ScoreListener {

    private static final Logger log = LoggerFactory.getLogger(ScoreListener.class);

    private final BuildRepository buildRepository;
    private final RecipeRepository recipeRepository;
    private final AccountApi accountApi;

    public ScoreListener(BuildRepository buildRepository, RecipeRepository recipeRepository,
            AccountApi accountApi) {
        this.buildRepository = buildRepository;
        this.recipeRepository = recipeRepository;
        this.accountApi = accountApi;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onVoteChanged(VoteChanged event) {
        int updated = switch (event.type()) {
            case BUILD -> buildRepository.addScore(event.id(), event.delta());
            case RECIPE -> recipeRepository.addScore(event.id(), event.delta());
            default -> -1; // other content types are handled by their own modules
        };
        if (updated < 0) {
            return;
        }
        // reputation grows from votes on someone else's content (self votes are rejected earlier)
        if (updated > 0 && event.ownerUserId() != null && event.ownerUserId() != event.voterId()) {
            accountApi.adjustReputation(event.ownerUserId(), event.delta());
            log.debug("Reputation adjusted: userId={} delta={}", event.ownerUserId(), event.delta());
        }
    }
}

package com.semiheren.lorecaravan.engagement.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.engagement.EngagementApi;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.VoteChanged;
import com.semiheren.lorecaravan.engagement.internal.dto.EngageResult;
import com.semiheren.lorecaravan.engagement.internal.entity.Vote;
import com.semiheren.lorecaravan.engagement.internal.repository.VoteRepository;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;

/** Voting and saving. The vote and the score/reputation listeners share one transaction. */
@Service
public class VoteService {

    private static final Logger log = LoggerFactory.getLogger(VoteService.class);

    private final VoteRepository voteRepository;
    private final TargetRegistry registry;
    private final EngagementApi engagementApi;
    private final ApplicationEventPublisher events;

    public VoteService(VoteRepository voteRepository, TargetRegistry registry, EngagementApi engagementApi,
            ApplicationEventPublisher events) {
        this.voteRepository = voteRepository;
        this.registry = registry;
        this.engagementApi = engagementApi;
        this.events = events;
    }

    /**
     * Sets the vote of a user. {@code value} is 1, -1 or 0 (remove); repeating the current value removes the vote.
     */
    @Transactional
    public EngageResult vote(long userId, TargetType type, long targetId, int value) {
        if (value < -1 || value > 1) {
            throw new BadRequestException("Vote value must be -1, 0 or 1");
        }
        TargetInfo info = registry.requireVisible(type, targetId);
        if (info.ownerUserId() != null && info.ownerUserId() == userId) {
            throw new ForbiddenException("Voting on own content is not allowed");
        }
        Vote existing = voteRepository.findForUpdate(userId, type, targetId).orElse(null);
        boolean toggle = true;
        if (existing == null && value != 0) {
            if (voteRepository.insertIgnore(userId, type.name(), targetId, value) == 1) {
                publish(info, userId, value);
                return result(userId, info);
            }
            // a concurrent request inserted the row first: continue with the regular update path, but a repeat of
            // the same value is that request's duplicate (double click), not a toggle
            existing = voteRepository.findForUpdate(userId, type, targetId).orElse(null);
            toggle = false;
        }
        int old = existing == null ? 0 : existing.getValue();
        int target = value == old && toggle ? 0 : value;
        if (existing != null && target != old) {
            if (target == 0) {
                voteRepository.delete(existing);
            } else {
                existing.setValue(target);
            }
            publish(info, userId, target - old);
        }
        return result(userId, info);
    }

    private void publish(TargetInfo info, long userId, int delta) {
        log.info("Vote changed: type={} id={} voterId={} delta={}", info.type(), info.id(), userId, delta);
        events.publishEvent(new VoteChanged(info.type(), info.id(), info.ownerUserId(), userId, delta));
    }

    private EngageResult result(long userId, TargetInfo info) {
        voteRepository.flush();
        boolean canVote = info.ownerUserId() == null || info.ownerUserId() != userId;
        return new EngageResult(engagementApi.state(userId, info.type(), info.id()), info.url(), canVote);
    }
}

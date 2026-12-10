package com.semiheren.lorecaravan.catalog.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.internal.dto.GameRequestForm;
import com.semiheren.lorecaravan.catalog.internal.dto.MyGameRequestResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.GameRequest;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException.Reason;
import com.semiheren.lorecaravan.catalog.internal.exception.DuplicateGameException;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRequestRepository;
import com.semiheren.lorecaravan.catalog.internal.validation.LinkParser;

/** Members ask for missing games (OYN-04). */
@Service
public class GameRequestService {

    public static final int MAX_REQUESTS_PER_DAY = 5;

    private static final Logger log = LoggerFactory.getLogger(GameRequestService.class);

    private final GameRequestRepository requestRepository;
    private final GameRepository gameRepository;

    public GameRequestService(GameRequestRepository requestRepository, GameRepository gameRepository) {
        this.requestRepository = requestRepository;
        this.gameRepository = gameRepository;
    }

    /**
     * Creates a pending request.
     *
     * @throws DuplicateGameException if a published game with the same name (case-insensitive) exists
     * @throws CatalogException       for invalid links or when the daily limit is reached
     */
    @Transactional
    public void submit(long userId, GameRequestForm form) {
        String name = form.name().trim();
        List<String> links = LinkParser.parseOrNull(form.links());
        if (links == null) {
            throw new CatalogException(Reason.INVALID_LINKS);
        }
        gameRepository.findPublishedLinksByName(name).stream().findFirst().ifPresent(existing -> {
            throw new DuplicateGameException(existing.getSlug(), existing.getName());
        });
        requestRepository.lockUser(userId);
        long recent = requestRepository.countByRequesterIdAndCreatedAtAfter(userId,
                Instant.now().minus(Duration.ofHours(24)));
        if (recent >= MAX_REQUESTS_PER_DAY) {
            log.warn("Game request limit reached: userId={}", userId);
            throw new CatalogException(Reason.REQUEST_LIMIT_REACHED);
        }
        String note = form.note() == null || form.note().isBlank() ? null : form.note().strip();
        GameRequest saved = requestRepository.save(
                new GameRequest(userId, name, links.isEmpty() ? null : String.join("\n", links), note));
        log.info("Game requested: requestId={} userId={}", saved.getId(), userId);
    }

    @Transactional(readOnly = true)
    public List<MyGameRequestResponse> mine(long userId) {
        return requestRepository.findMine(userId);
    }
}

package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.internal.dto.PatchForm;
import com.semiheren.lorecaravan.catalog.internal.dto.PatchResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.GamePatch;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException.Reason;
import com.semiheren.lorecaravan.catalog.internal.mapper.GameMapper;
import com.semiheren.lorecaravan.catalog.internal.repository.GamePatchRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Admin management of game patches. */
@Service
public class PatchService {

    private static final Logger log = LoggerFactory.getLogger(PatchService.class);

    private final GamePatchRepository patchRepository;
    private final GameRepository gameRepository;
    private final GameMapper mapper;

    public PatchService(GamePatchRepository patchRepository, GameRepository gameRepository, GameMapper mapper) {
        this.patchRepository = patchRepository;
        this.gameRepository = gameRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<PatchResponse> list(long gameId) {
        requireGame(gameId);
        return patchRepository.findByGameIdOrderByReleasedAtDescIdDesc(gameId).stream()
                .map(mapper::toPatchResponse).toList();
    }

    @Transactional
    public void add(long gameId, PatchForm form) {
        requireGame(gameId);
        String version = form.getVersion().trim();
        if (patchRepository.existsByGameIdAndVersion(gameId, version)) {
            throw new CatalogException(Reason.PATCH_VERSION_TAKEN);
        }
        String title = form.getTitle() == null || form.getTitle().isBlank() ? null : form.getTitle().strip();
        GamePatch saved = patchRepository.save(new GamePatch(gameId, version, title, form.getReleasedAt()));
        log.info("Patch added: gameId={} patchId={}", gameId, saved.getId());
    }

    @Transactional
    public void delete(long gameId, long patchId) {
        requireGame(gameId);
        if (patchRepository.deleteByIdAndGameId(patchId, gameId) == 0) {
            throw new NotFoundException("Patch not found");
        }
        log.info("Patch deleted: gameId={} patchId={}", gameId, patchId);
    }

    private void requireGame(long gameId) {
        if (!gameRepository.existsById(gameId)) {
            throw new NotFoundException("Game not found");
        }
    }
}

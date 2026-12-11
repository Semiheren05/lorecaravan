package com.semiheren.lorecaravan.catalog.internal.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.catalog.internal.dto.ClassForm;
import com.semiheren.lorecaravan.catalog.internal.dto.ClassResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.GameClass;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException.Reason;
import com.semiheren.lorecaravan.catalog.internal.repository.GameClassRepository;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRepository;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Admin management of the character classes of a game. */
@Service
public class ClassService {

    private static final Logger log = LoggerFactory.getLogger(ClassService.class);

    private final GameClassRepository classRepository;
    private final GameRepository gameRepository;

    public ClassService(GameClassRepository classRepository, GameRepository gameRepository) {
        this.classRepository = classRepository;
        this.gameRepository = gameRepository;
    }

    @Transactional(readOnly = true)
    public List<ClassResponse> list(long gameId) {
        requireGame(gameId);
        return classRepository.findByGameIdOrdered(gameId).stream()
                .map(c -> new ClassResponse(c.getId(), c.getSlug(), c.getName(), c.getSortOrder())).toList();
    }

    @Transactional
    public void add(long gameId, ClassForm form) {
        requireGame(gameId);
        String name = form.getName().strip();
        String requested = form.getSlug() == null ? "" : form.getSlug().strip();
        String slug = SlugService.slugify(requested.isEmpty() ? name : requested, 60);
        if (slug.isEmpty()) {
            throw new CatalogException(Reason.SLUG_TAKEN);
        }
        if (classRepository.existsByGameIdAndSlug(gameId, slug)) {
            throw new CatalogException(Reason.SLUG_TAKEN);
        }
        int order = form.getSortOrder() == null ? 0 : form.getSortOrder();
        GameClass saved = classRepository.save(new GameClass(gameId, slug, name, order));
        log.info("Class added: gameId={} classId={}", gameId, saved.getId());
    }

    /**
     * Deletes a class. A class that is used by builds violates a foreign key; the exception reaches the caller
     * after this transaction was rolled back.
     */
    @Transactional
    public void delete(long gameId, long classId) {
        requireGame(gameId);
        if (classRepository.deleteByIdAndGameId(classId, gameId) == 0) {
            throw new NotFoundException("Class not found");
        }
        log.info("Class deleted: gameId={} classId={}", gameId, classId);
    }

    private void requireGame(long gameId) {
        if (!gameRepository.existsById(gameId)) {
            throw new NotFoundException("Game not found");
        }
    }
}

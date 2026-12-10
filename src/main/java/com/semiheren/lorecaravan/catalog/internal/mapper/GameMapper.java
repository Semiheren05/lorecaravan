package com.semiheren.lorecaravan.catalog.internal.mapper;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.catalog.PatchSummary;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.FollowStateResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameCardRow;
import com.semiheren.lorecaravan.catalog.internal.dto.GameForm;
import com.semiheren.lorecaravan.catalog.internal.dto.GamePageResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.LabelResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.OptionResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.PatchInfoResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.PatchResponse;
import com.semiheren.lorecaravan.catalog.internal.entity.Game;
import com.semiheren.lorecaravan.catalog.internal.entity.GamePatch;
import com.semiheren.lorecaravan.catalog.internal.entity.Genre;
import com.semiheren.lorecaravan.catalog.internal.entity.Platform;
import com.semiheren.lorecaravan.catalog.internal.entity.Tag;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;

/** Converts catalog entities and query rows to DTOs. Collections on {@link Game} must already be loaded. */
@Component
public class GameMapper {

    private final MessageSource messages;

    public GameMapper(MessageSource messages) {
        this.messages = messages;
    }

    public OptionResponse toOption(Genre genre) {
        return new OptionResponse(genre.getId(), genre.getSlug(), genre.getName());
    }

    public OptionResponse toOption(Platform platform) {
        return new OptionResponse(platform.getId(), platform.getSlug(), platform.getName());
    }

    public GameCardResponse toCard(GameCardRow row, Map<Long, String> coverKeys, Map<Long, List<String>> genres) {
        String key = row.coverMediaId() == null ? null : coverKeys.get(row.coverMediaId());
        return new GameCardResponse(row.slug(), row.name(), key == null ? null : "/media/" + key,
                genres.getOrDefault(row.id(), List.of()));
    }

    public PatchSummary toPatchSummary(GamePatch patch) {
        return new PatchSummary(patch.getId(), patch.getVersion(), patch.getReleasedAt());
    }

    public PatchResponse toPatchResponse(GamePatch patch) {
        return new PatchResponse(patch.getId(), patch.getVersion(), patch.getTitle(), patch.getReleasedAt());
    }

    public GamePageResponse toPage(Game game, String coverKey, GamePatch latestPatch, FollowStateResponse follow) {
        String summary = game.getSummary();
        String meta = summary != null && !summary.isBlank() ? summary : messages.getMessage("game.meta.default", new Object[] {game.getName()}, LocaleContextHolder.getLocale());
        return new GamePageResponse(game.getId(), game.getSlug(), game.getName(), summary,
                paragraphs(game.getDescription()), coverKey == null ? null : "/media/" + coverKey,
                game.getGenres().stream().sorted(Comparator.comparing(Genre::getName)).map(this::label).toList(),
                game.getPlatforms().stream().sorted(Comparator.comparing(Platform::getName)).map(this::label).toList(),
                game.getTags().stream().sorted(Comparator.comparing(Tag::getName)).map(this::label).toList(),
                game.getReleaseDate(), game.getDeveloperName(), game.getPublisherName(), game.isMmorpg(),
                game.getStatus() == GameStatus.DRAFT,
                latestPatch == null ? null : new PatchInfoResponse(latestPatch.getVersion(), latestPatch.getReleasedAt()),
                follow, meta);
    }

    public AdminGameResponse toAdminGame(Game game, String coverKey) {
        return new AdminGameResponse(game.getId(), game.getSlug(), game.getName(), game.getStatus(),
                coverKey == null ? null : "/media/" + coverKey);
    }

    public GameForm toForm(Game game) {
        return new GameForm(game.getName(), game.getSlug(), game.getSummary(), game.getDescription(),
                game.getDeveloperName(), game.getPublisherName(), game.getReleaseDate(), game.isMmorpg(),
                game.getGenres().stream().map(Genre::getId).sorted().toList(),
                game.getPlatforms().stream().map(Platform::getId).sorted().toList(),
                game.getTags().stream().map(Tag::getName).sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(Collectors.joining(", ")));
    }

    /** Copies the scalar fields of the form; relations are handled by the service. */
    public void applyScalars(Game game, GameForm form) {
        game.setName(form.getName().trim());
        game.setSummary(blankToNull(form.getSummary()));
        game.setDescription(blankToNull(form.getDescription()));
        game.setDeveloperName(form.getDeveloperName().trim());
        game.setPublisherName(blankToNull(form.getPublisherName()));
        game.setReleaseDate(form.getReleaseDate());
        game.setMmorpg(Boolean.TRUE.equals(form.getMmorpg()));
    }

    /** Description text to paragraphs (separated by blank lines). Plain text only, no markup. */
    static List<String> paragraphs(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.strip().split("\\R\\s*\\R"))
                .map(String::strip)
                .filter(paragraph -> !paragraph.isEmpty())
                .toList();
    }

    private LabelResponse label(Genre genre) {
        return new LabelResponse(genre.getSlug(), genre.getName());
    }

    private LabelResponse label(Platform platform) {
        return new LabelResponse(platform.getSlug(), platform.getName());
    }

    private LabelResponse label(Tag tag) {
        return new LabelResponse(tag.getSlug(), tag.getName());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

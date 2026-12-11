package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.HashSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;
import com.semiheren.lorecaravan.wiki.internal.dto.CategoryLink;
import com.semiheren.lorecaravan.wiki.internal.markup.WikiMarkup;
import com.semiheren.lorecaravan.wiki.internal.repository.WikiPageRepository;

/** Renders wiki source: wiki syntax first (links, categories), then Markdown with the sanitizer. */
@Service
public class WikiRenderService {

    /** The transformed source can be longer than the stored one (links), so the renderer limit has room. */
    private static final int RENDER_MAX = 400_000;

    private final WikiMarkup markup;
    private final MarkdownRenderer markdown;
    private final WikiPageRepository pageRepository;

    public WikiRenderService(WikiMarkup markup, MarkdownRenderer markdown, WikiPageRepository pageRepository) {
        this.markup = markup;
        this.markdown = markdown;
        this.pageRepository = pageRepository;
    }

    /** Sanitized HTML and the categories of the source. */
    public record Rendered(String html, List<CategoryLink> categories) {
    }

    /** Which links exist is decided with one query for the whole page. */
    @Transactional(readOnly = true)
    public Rendered render(long gameId, String gameSlug, String source) {
        WikiMarkup.Result result = markup.transform(gameSlug, source,
                slugs -> new HashSet<>(pageRepository.findPublishedSlugs(gameId, slugs)));
        List<CategoryLink> categories = result.categories().stream()
                .map(category -> new CategoryLink(category.slug(), category.name())).toList();
        return new Rendered(markdown.render(result.markdown(), RENDER_MAX), categories);
    }
}

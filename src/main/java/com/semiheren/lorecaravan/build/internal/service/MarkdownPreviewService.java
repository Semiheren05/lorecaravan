package com.semiheren.lorecaravan.build.internal.service;

import org.springframework.stereotype.Service;

import com.semiheren.lorecaravan.shared.markdown.MarkdownRenderer;

/** Renders the "Preview" of Markdown fields in the build and recipe forms. */
@Service
public class MarkdownPreviewService {

    private final MarkdownRenderer markdown;

    public MarkdownPreviewService(MarkdownRenderer markdown) {
        this.markdown = markdown;
    }

    /** Sanitized HTML of {@code text}, cut at {@code maxLength} characters. */
    public String render(String text, int maxLength) {
        return markdown.render(text, maxLength);
    }
}

package com.semiheren.lorecaravan.wiki.internal.markup;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.shared.text.Slugify;

/**
 * Server side wiki syntax, applied to the source before it is rendered as Markdown:
 * <ul>
 *   <li>{@code [[Page Title]]} and {@code [[Page Title|link text]]} become Markdown links to the page; when the page
 *   does not exist (or is not published) the link goes to the "create page" form and is styled as missing;</li>
 *   <li>{@code [[Category:Name]]} is removed from the text and returned as a category.</li>
 * </ul>
 * Fenced code blocks and inline code spans are left alone. The link text is escaped, so nothing but a plain
 * Markdown link can come out of this class; the result still goes through the Markdown renderer and its sanitizer.
 * Known limits: indented code blocks and inline code spans that span several lines are not recognized.
 */
@Component
public class WikiMarkup {

    public static final int SLUG_MAX = 140;
    public static final int TITLE_MAX = 160;
    public static final int CATEGORY_MAX = 80;

    /** Different link targets of one page that are looked up; further targets stay plain text. */
    public static final int MAX_LINK_TARGETS = 500;

    private static final Pattern LINK = Pattern.compile("\\[\\[([^\\[\\]\\r\\n]{1,400})]]");
    private static final Pattern CATEGORY = Pattern.compile("(?i)^category\\s*:\\s*(.*)$");
    private static final Pattern FENCE_OPEN = Pattern.compile("^ {0,3}(`{3,}|~{3,}).*$");
    private static final Pattern BACKTICKS = Pattern.compile("`+");

    /** A category found in the source. */
    public record Category(String slug, String name) {
    }

    /** The Markdown to render and the categories of the page. */
    public record Result(String markdown, List<Category> categories) {
    }

    private record Segment(String text, boolean code) {
    }

    /**
     * Transforms the source.
     *
     * @param gameSlug       slug of the game (links stay inside its wiki)
     * @param publishedSlugs asks which of the given page slugs exist as published pages; called at most once
     */
    public Result transform(String gameSlug, String source, Function<Collection<String>, Set<String>> publishedSlugs) {
        List<Segment> segments = segments(source == null ? "" : source);
        Set<String> targets = new LinkedHashSet<>();
        for (Segment segment : segments) {
            if (!segment.code()) {
                Matcher matcher = LINK.matcher(segment.text());
                while (matcher.find()) {
                    Target target = parseTarget(matcher.group(1));
                    if (target.kind() == Kind.PAGE && (targets.size() < MAX_LINK_TARGETS || targets.contains(target.slug()))) {
                        targets.add(target.slug());
                    }
                }
            }
        }
        Set<String> existing = targets.isEmpty() ? Set.of() : publishedSlugs.apply(targets);

        Map<String, Category> categories = new LinkedHashMap<>();
        StringBuilder out = new StringBuilder(source == null ? 0 : source.length() + 64);
        for (Segment segment : segments) {
            if (segment.code()) {
                out.append(segment.text());
                continue;
            }
            String text = segment.text();
            Matcher matcher = LINK.matcher(text);
            int last = 0;
            while (matcher.find()) {
                Target target = parseTarget(matcher.group(1));
                String replacement = switch (target.kind()) {
                    case CATEGORY -> {
                        categories.putIfAbsent(target.slug(), new Category(target.slug(), target.title()));
                        yield "";
                    }
                    case PAGE -> targets.contains(target.slug())
                            ? link(gameSlug, target, existing.contains(target.slug()))
                            : escape(matcher.group());
                    case LITERAL -> escape(matcher.group());
                };
                out.append(text, last, matcher.start()).append(replacement);
                last = matcher.end();
            }
            out.append(text, last, text.length());
        }
        return new Result(out.toString(), List.copyOf(categories.values()));
    }

    /** The categories of the source (code is ignored); no page lookup needed. */
    public List<Category> categories(String source) {
        return transform("x", source, slugs -> Set.of()).categories();
    }

    private enum Kind { PAGE, CATEGORY, LITERAL }

    private record Target(Kind kind, String slug, String title, String label) {
    }

    private static Target parseTarget(String inner) {
        int bar = inner.indexOf('|');
        String targetText = collapse(bar < 0 ? inner : inner.substring(0, bar));
        String label = bar < 0 ? "" : collapse(inner.substring(bar + 1));
        Matcher category = CATEGORY.matcher(targetText);
        if (category.matches()) {
            String name = collapse(category.group(1));
            String slug = Slugify.slugify(name, CATEGORY_MAX);
            if (name.isEmpty() || name.length() > CATEGORY_MAX || slug.isEmpty()) {
                return new Target(Kind.LITERAL, "", "", "");
            }
            return new Target(Kind.CATEGORY, slug, name, "");
        }
        String slug = Slugify.slugify(targetText, SLUG_MAX);
        if (targetText.isEmpty() || targetText.length() > TITLE_MAX || slug.isEmpty()) {
            return new Target(Kind.LITERAL, "", "", "");
        }
        return new Target(Kind.PAGE, slug, targetText, label.isEmpty() ? targetText : label);
    }

    private static String link(String gameSlug, Target target, boolean exists) {
        String url = "/games/" + gameSlug + "/wiki/"
                + (exists ? target.slug() : "new?title=" + URLEncoder.encode(target.title(), StandardCharsets.UTF_8));
        return "[" + escape(target.label()) + "](" + url + ")";
    }

    private static String collapse(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    /** Backslash-escapes every ASCII punctuation character, which is always valid in CommonMark. */
    static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 128 && !Character.isLetterOrDigit(c) && c > 32 && c != 127) {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** Splits the source into code (fenced blocks, inline spans) and plain text. */
    private static List<Segment> segments(String source) {
        String normalized = source.replace("\r\n", "\n").replace('\r', '\n');
        List<Segment> segments = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        String[] lines = normalized.split("\n", -1);
        String fence = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String eol = i < lines.length - 1 ? "\n" : "";
            if (fence != null) {
                flush(segments, plain);
                segments.add(new Segment(line + eol, true));
                if (closesFence(line, fence)) {
                    fence = null;
                }
                continue;
            }
            Matcher open = FENCE_OPEN.matcher(line);
            if (open.matches()) {
                fence = open.group(1);
                flush(segments, plain);
                segments.add(new Segment(line + eol, true));
                continue;
            }
            inline(line, segments, plain);
            plain.append(eol);
        }
        flush(segments, plain);
        return segments;
    }

    private static boolean closesFence(String line, String fence) {
        String trimmed = line.strip();
        return trimmed.length() >= fence.length() && trimmed.chars().allMatch(c -> c == fence.charAt(0));
    }

    private static void flush(List<Segment> segments, StringBuilder plain) {
        if (!plain.isEmpty()) {
            segments.add(new Segment(plain.toString(), false));
            plain.setLength(0);
        }
    }

    /** Inline code spans: a backtick run closes at the next run of the same length. */
    private static void inline(String line, List<Segment> segments, StringBuilder plain) {
        Matcher matcher = BACKTICKS.matcher(line);
        int position = 0;
        while (matcher.find(position)) {
            int start = matcher.start();
            int length = matcher.end() - start;
            int close = -1;
            Matcher scan = BACKTICKS.matcher(line);
            int from = matcher.end();
            while (scan.find(from)) {
                if (scan.end() - scan.start() == length) {
                    close = scan.end();
                    break;
                }
                from = scan.end();
            }
            if (close < 0) {
                plain.append(line, position, matcher.end());
                position = matcher.end();
                continue;
            }
            plain.append(line, position, start);
            flush(segments, plain);
            segments.add(new Segment(line.substring(start, close), true));
            position = close;
        }
        plain.append(line, Math.min(position, line.length()), line.length());
    }
}

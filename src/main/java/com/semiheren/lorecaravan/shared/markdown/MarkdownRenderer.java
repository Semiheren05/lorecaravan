package com.semiheren.lorecaravan.shared.markdown;

import java.util.List;

import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.springframework.stereotype.Component;

import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

/**
 * Renders user-written Markdown to safe HTML. Raw HTML in the input is escaped, unsafe URLs are dropped by the
 * renderer and the result is passed through an allow-list sanitizer, so the output may be rendered with
 * {@code th:utext}. Headings are shifted so that no {@code h1} is produced (the page owns the h1).
 */
@Component
public class MarkdownRenderer {

    /** Default maximum input length in characters. */
    public static final int DEFAULT_MAX_LENGTH = 20_000;

    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements("p", "br", "strong", "em", "del", "code", "pre", "blockquote", "ul", "ol", "li",
                    "h2", "h3", "h4", "table", "thead", "tbody", "tr", "th", "td", "hr")
            .allowUrlProtocols("http", "https", "mailto")
            .allowAttributes("href").onElements("a")
            .allowAttributes("rel").matching(java.util.regex.Pattern.compile("nofollow noopener ugc")).onElements("a")
            .allowAttributes("class").matching(java.util.regex.Pattern.compile("wiki-missing")).onElements("a")
            .allowElements(MarkdownRenderer::forceLinkRel, "a")
            .toFactory();

    /** Site-relative link to the "create page" form of a wiki: such links are styled as missing pages. */
    private static final java.util.regex.Pattern WIKI_MISSING_HREF =
            java.util.regex.Pattern.compile("^/games/[a-z0-9-]+/wiki/new\\?title=.*$");

    /**
     * Every link gets exactly this rel value (any rel from the input is replaced). Links to the wiki "create page"
     * form get the class {@code wiki-missing}; no other class can get through (the policy allows only that value).
     */
    private static String forceLinkRel(String elementName, List<String> attrs) {
        String href = null;
        for (int i = 0; i < attrs.size(); i += 2) {
            if ("href".equalsIgnoreCase(attrs.get(i))) {
                href = attrs.get(i + 1);
            }
        }
        for (int i = 0; i < attrs.size(); i += 2) {
            String name = attrs.get(i);
            if ("rel".equalsIgnoreCase(name) || "class".equalsIgnoreCase(name)) {
                attrs.remove(i + 1);
                attrs.remove(i);
                i -= 2;
            }
        }
        attrs.add("rel");
        attrs.add("nofollow noopener ugc");
        if (href != null && WIKI_MISSING_HREF.matcher(href).matches()) {
            attrs.add("class");
            attrs.add("wiki-missing");
        }
        return elementName;
    }

    private final Parser parser;
    private final HtmlRenderer renderer;

    public MarkdownRenderer() {
        List<Extension> extensions = List.of(TablesExtension.create(), StrikethroughExtension.create(),
                AutolinkExtension.create());
        this.parser = Parser.builder().extensions(extensions).build();
        this.renderer = HtmlRenderer.builder().extensions(extensions).escapeHtml(true).sanitizeUrls(true).build();
    }

    /** Renders with {@link #DEFAULT_MAX_LENGTH}. */
    public String render(String markdown) {
        return render(markdown, DEFAULT_MAX_LENGTH);
    }

    /**
     * Renders Markdown to sanitized HTML.
     *
     * @param markdown  source; null or blank gives an empty string
     * @param maxLength input longer than this is cut off before parsing (protects against huge inputs)
     */
    public String render(String markdown, int maxLength) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }
        String source = markdown.length() > maxLength ? markdown.substring(0, Math.max(0, maxLength)) : markdown;
        Node document = parser.parse(source);
        document.accept(new HeadingShifter());
        return POLICY.sanitize(renderer.render(document));
    }

    /** h1 becomes h2; levels beyond 4 become h4 (the sanitizer allows h2 to h4 only). */
    private static final class HeadingShifter extends AbstractVisitor {
        @Override
        public void visit(Heading heading) {
            heading.setLevel(Math.min(4, Math.max(2, heading.getLevel() + (heading.getLevel() == 1 ? 1 : 0))));
            visitChildren(heading);
        }
    }
}

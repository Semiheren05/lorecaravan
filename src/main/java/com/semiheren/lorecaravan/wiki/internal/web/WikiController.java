package com.semiheren.lorecaravan.wiki.internal.web;

import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.MessageSource;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;
import com.semiheren.lorecaravan.wiki.internal.dto.CategoryPageResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiIndexResponse;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiPageResponse;
import com.semiheren.lorecaravan.wiki.internal.service.WikiQueryService;

/** The wiki tab of a game page and the public read-only wiki pages. */
@Controller
public class WikiController {

    private final WikiQueryService queryService;
    private final MessageSource messages;

    public WikiController(WikiQueryService queryService, MessageSource messages) {
        this.queryService = queryService;
        this.messages = messages;
    }

    @GetMapping("/games/{slug}/wiki")
    public String index(@PathVariable String slug, @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "notice", required = false) String notice, HttpServletRequest request,
            HttpServletResponse response, Model model, Locale locale) {
        WikiIndexResponse index = queryService.index(slug, q, page);
        model.addAttribute("index", index);
        model.addAttribute("game", index.game());
        model.addAttribute("notice", WikiNotices.key(notice));
        model.addAttribute("metaDescription",
                messages.getMessage("wiki.meta.index", new Object[] {index.game().name()}, locale));
        boolean fragment = HtmxRequests.wantsFragment(request);
        model.addAttribute("htmxFragment", fragment);
        HtmxRequests.markVaryOnHtmx(response);
        return fragment ? "wiki/index :: tabContent" : "wiki/index";
    }

    @GetMapping("/games/{slug}/wiki/category/{categorySlug}")
    public String category(@PathVariable String slug, @PathVariable String categorySlug,
            @RequestParam(name = "page", required = false) String page, Model model) {
        CategoryPageResponse category = queryService.category(slug, categorySlug, page);
        model.addAttribute("category", category);
        model.addAttribute("game", category.game());
        return "wiki/category";
    }

    @GetMapping("/games/{slug}/wiki/{pageSlug}")
    public String page(@PathVariable String slug, @PathVariable String pageSlug,
            @RequestParam(name = "notice", required = false) String notice, @AuthenticationPrincipal CurrentUser user,
            Model model, Locale locale) {
        WikiPageResponse wikiPage = queryService.page(slug, pageSlug, user);
        model.addAttribute("wikiPage", wikiPage);
        model.addAttribute("game", wikiPage.game());
        model.addAttribute("notice", WikiNotices.key(notice));
        model.addAttribute("metaDescription", messages.getMessage("wiki.meta.page",
                new Object[] {wikiPage.title(), wikiPage.game().name()}, locale));
        return "wiki/page";
    }

    @GetMapping("/games/{slug}/wiki/{pageSlug}/history")
    public String history(@PathVariable String slug, @PathVariable String pageSlug,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "notice", required = false) String notice, @AuthenticationPrincipal CurrentUser user,
            Model model) {
        var history = queryService.history(slug, pageSlug, user, page);
        model.addAttribute("history", history);
        model.addAttribute("game", history.game());
        model.addAttribute("notice", WikiNotices.key(notice));
        return "wiki/history";
    }

    @GetMapping("/games/{slug}/wiki/{pageSlug}/revisions/{revisionId}")
    public String revision(@PathVariable String slug, @PathVariable String pageSlug,
            @PathVariable String revisionId, @AuthenticationPrincipal CurrentUser user, Model model) {
        var revision = queryService.revision(slug, pageSlug, parseId(revisionId), user);
        model.addAttribute("revision", revision);
        model.addAttribute("game", revision.game());
        return "wiki/revision";
    }

    @GetMapping("/games/{slug}/wiki/{pageSlug}/diff")
    public String diff(@PathVariable String slug, @PathVariable String pageSlug,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to, @AuthenticationPrincipal CurrentUser user,
            Model model) {
        var diff = queryService.diff(slug, pageSlug, from, to, user);
        model.addAttribute("compare", diff);
        model.addAttribute("game", diff.game());
        return "wiki/diff";
    }

    /** Rendered preview of the edit form (the wiki syntax is applied as on the page). Members only. */
    @PostMapping("/games/{slug}/wiki/preview")
    public String preview(@PathVariable String slug,
            @RequestParam(name = "contentMd", required = false) String contentMd, Model model) {
        model.addAttribute("previewHtml", queryService.preview(slug, contentMd));
        return "wiki/parts :: preview";
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new NotFoundException("Revision not found");
        }
    }
}

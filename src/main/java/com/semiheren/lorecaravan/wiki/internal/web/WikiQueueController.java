package com.semiheren.lorecaravan.wiki.internal.web;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.internal.dto.RejectRevisionForm;
import com.semiheren.lorecaravan.wiki.internal.entity.RejectReason;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.service.WikiReviewService;

/** The approval queue for wiki edits (editors, moderators and admins). */
@Controller
@PreAuthorize("hasAnyRole('EDITOR', 'MODERATOR', 'ADMIN')")
public class WikiQueueController {

    private final WikiReviewService reviewService;

    public WikiQueueController(WikiReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/wiki/queue")
    public String queue(@RequestParam(name = "game", required = false) String game,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "notice", required = false) String notice, @AuthenticationPrincipal CurrentUser user,
            Model model) {
        model.addAttribute("queue", reviewService.queue(user, game, page));
        model.addAttribute("notice", WikiNotices.key(notice));
        return "wiki/queue";
    }

    @GetMapping("/wiki/queue/{revisionId}")
    public String review(@PathVariable String revisionId, @AuthenticationPrincipal CurrentUser user, Model model) {
        return reviewView(model, user, parseId(revisionId), false);
    }

    @PostMapping("/wiki/queue/{revisionId}/approve")
    public String approve(@PathVariable String revisionId,
            @RequestParam(name = "version", required = false) Integer version,
            @AuthenticationPrincipal CurrentUser user) {
        try {
            reviewService.approve(user, parseId(revisionId), version);
            return "redirect:/wiki/queue?notice=approved";
        } catch (WikiException e) {
            return "redirect:/wiki/queue?notice=" + notice(e);
        }
    }

    @PostMapping("/wiki/queue/{revisionId}/reject")
    public String reject(@PathVariable String revisionId, @Valid @ModelAttribute("rejectForm") RejectRevisionForm form,
            BindingResult result, @RequestParam(name = "version", required = false) Integer version,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        long id = parseId(revisionId);
        if (result.hasErrors()) {
            return reviewView(model, user, id, true);
        }
        try {
            reviewService.reject(user, id, form, version);
            return "redirect:/wiki/queue?notice=rejected";
        } catch (WikiException e) {
            return "redirect:/wiki/queue?notice=" + notice(e);
        }
    }

    private static String notice(WikiException e) {
        return "wiki.error.changed".equals(e.getMessageKey()) ? "changed" : "reviewed";
    }

    private String reviewView(Model model, CurrentUser user, long id, boolean rejectError) {
        var review = reviewService.review(user, id);
        model.addAttribute("review", review);
        model.addAttribute("game", review.game());
        model.addAttribute("rejectError", rejectError);
        model.addAttribute("rejectReasons", java.util.Arrays.stream(RejectReason.values()).map(Enum::name).toList());
        if (!model.containsAttribute("rejectForm")) {
            model.addAttribute("rejectForm", new RejectRevisionForm("", ""));
        }
        return "wiki/review";
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new NotFoundException("Revision not found");
        }
    }
}

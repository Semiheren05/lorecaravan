package com.semiheren.lorecaravan.engagement.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentRef;
import com.semiheren.lorecaravan.engagement.internal.dto.EngageResult;
import com.semiheren.lorecaravan.engagement.internal.exception.EngagementException;
import com.semiheren.lorecaravan.engagement.internal.service.CommentService;
import com.semiheren.lorecaravan.engagement.internal.service.FavoriteService;
import com.semiheren.lorecaravan.engagement.internal.service.VoteService;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** Votes, favorites and the comment list/form of any content type ({@code /engage/{type}/{id}/...}). */
@Controller
public class EngageController {

    private final VoteService voteService;
    private final FavoriteService favoriteService;
    private final CommentService commentService;

    public EngageController(VoteService voteService, FavoriteService favoriteService,
            CommentService commentService) {
        this.voteService = voteService;
        this.favoriteService = favoriteService;
        this.commentService = commentService;
    }

    @PostMapping("/engage/{type}/{id}/vote")
    public ModelAndView vote(@PathVariable String type, @PathVariable long id,
            @RequestParam(defaultValue = "") String value, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request) {
        return box(voteService.vote(user.id(), EngageSupport.type(type), id, parseValue(value)), request);
    }

    @PostMapping("/engage/{type}/{id}/favorite")
    public ModelAndView favorite(@PathVariable String type, @PathVariable long id,
            @AuthenticationPrincipal CurrentUser user, HttpServletRequest request) {
        return box(favoriteService.favorite(user.id(), EngageSupport.type(type), id), request);
    }

    @PostMapping("/engage/{type}/{id}/unfavorite")
    public ModelAndView unfavorite(@PathVariable String type, @PathVariable long id,
            @RequestParam(required = false) String from, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request) {
        EngageResult result = favoriteService.unfavorite(user.id(), EngageSupport.type(type), id);
        if ("saved".equals(from) && !EngageSupport.fragment(request)) {
            // removal from the saved list: back to the list (the content page may no longer exist)
            return EngageSupport.redirect("/me/saved");
        }
        return box(result, request);
    }

    /** Public. HTMX gets the fragment; other requests get a standalone page (no-JS fallback for paging). */
    @GetMapping("/engage/{type}/{id}/comments")
    public String comments(@PathVariable String type, @PathVariable long id,
            @RequestParam(required = false) String page, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        model.addAttribute("section", commentService.section(EngageSupport.type(type), id, page, user));
        HtmxRequests.markVaryOnHtmx(response);
        return EngageSupport.fragment(request) ? "engagement/comments :: section" : "engagement/comments-page";
    }

    @PostMapping("/engage/{type}/{id}/comments")
    public ModelAndView postComment(@PathVariable String type, @PathVariable long id,
            @RequestParam(defaultValue = "") String body, @RequestParam(required = false) String parentId,
            @AuthenticationPrincipal CurrentUser user, HttpServletRequest request) {
        TargetType targetType = EngageSupport.type(type);
        try {
            CommentRef ref = commentService.post(user, targetType, id, body, parentId);
            return afterChange(ref, user, request, null, null);
        } catch (EngagementException e) {
            return render(targetType, id, user, request, e.getReason().messageKey(), parentId == null ? body : null);
        }
    }

    private ModelAndView box(EngageResult result, HttpServletRequest request) {
        if (!EngageSupport.fragment(request)) {
            return EngageSupport.redirect(result.targetUrl());
        }
        ModelAndView mav = new ModelAndView("engagement/box :: box");
        mav.addObject("engage", result.state());
        mav.addObject("nextUrl", result.targetUrl());
        mav.addObject("canVote", result.canVote());
        return mav;
    }

    /** After a successful change: the refreshed comment section (HTMX) or a redirect to the content page. */
    static ModelAndView afterChangeView(CommentService service, CommentRef ref, CurrentUser user,
            HttpServletRequest request, String error, String draft) {
        boolean fragment = EngageSupport.fragment(request);
        if (!fragment && error == null) {
            return EngageSupport.redirect(ref.targetUrl() + "#comments");
        }
        // a rejected edit without HTMX shows the standalone comments page with the message instead of redirecting
        ModelAndView mav = new ModelAndView(fragment ? "engagement/comments :: section" : "engagement/comments-page");
        mav.addObject("section", service.section(ref.type(), ref.targetId(), "0", user));
        mav.addObject("commentError", error);
        mav.addObject("draft", draft);
        return mav;
    }

    private ModelAndView afterChange(CommentRef ref, CurrentUser user, HttpServletRequest request, String error,
            String draft) {
        return afterChangeView(commentService, ref, user, request, error, draft);
    }

    private ModelAndView render(TargetType type, long id, CurrentUser user, HttpServletRequest request, String error,
            String draft) {
        ModelAndView mav = new ModelAndView(
                EngageSupport.fragment(request) ? "engagement/comments :: section" : "engagement/comments-page");
        mav.addObject("section", commentService.section(type, id, "0", user));
        mav.addObject("commentError", error);
        mav.addObject("draft", draft);
        return mav;
    }

    private static int parseValue(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException("Vote value must be -1, 0 or 1");
        }
    }
}

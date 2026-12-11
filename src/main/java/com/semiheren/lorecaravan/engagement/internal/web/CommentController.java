package com.semiheren.lorecaravan.engagement.internal.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.engagement.internal.dto.CommentRef;
import com.semiheren.lorecaravan.engagement.internal.exception.EngagementException;
import com.semiheren.lorecaravan.engagement.internal.service.CommentService;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Edit and delete of single comments. */
@Controller
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping("/comments/{id}/edit")
    public ModelAndView edit(@PathVariable long id, @RequestParam(defaultValue = "") String body,
            @AuthenticationPrincipal CurrentUser user, HttpServletRequest request) {
        try {
            CommentRef ref = commentService.edit(user, id, body);
            return EngageController.afterChangeView(commentService, ref, user, request, null, null);
        } catch (EngagementException e) {
            // the comment exists (edit() checked it before validating the body); show the section with a message
            CommentRef ref = commentService.refOf(id);
            return EngageController.afterChangeView(commentService, ref, user, request, e.getReason().messageKey(),
                    null);
        }
    }

    @PostMapping("/comments/{id}/delete")
    public ModelAndView delete(@PathVariable long id, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request) {
        CommentRef ref = commentService.delete(user, id);
        try {
            return EngageController.afterChangeView(commentService, ref, user, request, null, null);
        } catch (NotFoundException e) {
            // a moderator removed a comment of content that is no longer visible: there is no section to refresh
            if (EngageSupport.fragment(request)) {
                return new ModelAndView((model, req, res) -> res.setHeader("HX-Refresh", "true"));
            }
            return EngageSupport.redirect("/");
        }
    }
}

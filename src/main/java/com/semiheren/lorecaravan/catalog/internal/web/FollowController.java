package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.internal.dto.FollowStateResponse;
import com.semiheren.lorecaravan.catalog.internal.service.FollowService;

/** Follow/unfollow buttons and the followed-games list. */
@Controller
public class FollowController {

    private final FollowService followService;

    public FollowController(FollowService followService) {
        this.followService = followService;
    }

    @PostMapping("/games/{slug}/follow")
    public ModelAndView follow(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request) {
        return respond(followService.follow(slug, user.id(), user.hasRole("ADMIN")), request);
    }

    @PostMapping("/games/{slug}/unfollow")
    public ModelAndView unfollow(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request) {
        return respond(followService.unfollow(slug, user.id(), user.hasRole("ADMIN")), request);
    }

    /** HTMX: the list fragment embedded in /me. Otherwise a full page (also the no-JS fallback). */
    @GetMapping("/me/followed-games")
    public String followedGames(@AuthenticationPrincipal CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, Model model) {
        model.addAttribute("games", followService.followedGames(user.id()));
        HtmxRequests.markVaryOnHtmx(response);
        return HtmxRequests.wantsFragment(request) ? "catalog/followed-games :: list" : "catalog/followed-games";
    }

    private ModelAndView respond(FollowStateResponse state, HttpServletRequest request) {
        if (HtmxRequests.wantsFragment(request)) {
            ModelAndView fragment = new ModelAndView("catalog/follow-box :: followBox");
            fragment.addObject("follow", state);
            return fragment;
        }
        RedirectView redirect = new RedirectView("/games/" + state.slug(), true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}

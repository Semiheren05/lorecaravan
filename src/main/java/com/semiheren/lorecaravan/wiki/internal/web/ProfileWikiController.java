package com.semiheren.lorecaravan.wiki.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.semiheren.lorecaravan.shared.web.HtmxRequests;
import com.semiheren.lorecaravan.wiki.internal.service.ProfileWikiService;

/** Wiki contributions of a user, embedded into the public profile through HTMX (no module dependency). */
@Controller
public class ProfileWikiController {

    private final ProfileWikiService profileWikiService;

    public ProfileWikiController(ProfileWikiService profileWikiService) {
        this.profileWikiService = profileWikiService;
    }

    @GetMapping("/u/{username}/wiki")
    public String wiki(@PathVariable String username, HttpServletRequest request, HttpServletResponse response,
            Model model) {
        model.addAttribute("contrib", profileWikiService.forUser(username));
        HtmxRequests.markVaryOnHtmx(response);
        return HtmxRequests.wantsFragment(request) ? "wiki/profile-wiki :: list" : "wiki/profile-wiki";
    }
}

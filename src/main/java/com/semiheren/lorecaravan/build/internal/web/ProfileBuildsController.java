package com.semiheren.lorecaravan.build.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.semiheren.lorecaravan.build.internal.service.ProfileBuildsService;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** Build contributions of a user, embedded into the public profile through HTMX (no module dependency). */
@Controller
public class ProfileBuildsController {

    private final ProfileBuildsService profileBuildsService;

    public ProfileBuildsController(ProfileBuildsService profileBuildsService) {
        this.profileBuildsService = profileBuildsService;
    }

    @GetMapping("/u/{username}/builds")
    public String builds(@PathVariable String username, HttpServletRequest request, HttpServletResponse response,
            Model model) {
        model.addAttribute("contrib", profileBuildsService.forUser(username));
        HtmxRequests.markVaryOnHtmx(response);
        return HtmxRequests.wantsFragment(request) ? "build/profile-builds :: list" : "build/profile-builds";
    }
}

package com.semiheren.lorecaravan.account.internal.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.service.ProfileService;

/** Private account page and public profile page. */
@Controller
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/me")
    public String me(@AuthenticationPrincipal CurrentUser user, Model model) {
        model.addAttribute("account", profileService.getAccount(user.id()));
        return "me";
    }

    @GetMapping("/u/{username}")
    public String publicProfile(@PathVariable String username, Model model) {
        model.addAttribute("profile", profileService.getPublicProfile(username));
        return "profile";
    }
}

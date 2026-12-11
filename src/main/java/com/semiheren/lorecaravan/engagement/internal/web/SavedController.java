package com.semiheren.lorecaravan.engagement.internal.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.engagement.internal.service.SavedService;

/** The signed-in user's saved (favorite) content. */
@Controller
public class SavedController {

    private final SavedService savedService;

    public SavedController(SavedService savedService) {
        this.savedService = savedService;
    }

    @GetMapping("/me/saved")
    public String saved(@RequestParam(required = false) String page, @AuthenticationPrincipal CurrentUser user,
            Model model) {
        model.addAttribute("saved", savedService.page(user.id(), page));
        return "engagement/saved";
    }
}

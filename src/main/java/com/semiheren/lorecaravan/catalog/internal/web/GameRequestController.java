package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.internal.dto.GameRequestForm;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.DuplicateGameException;
import com.semiheren.lorecaravan.catalog.internal.service.GameRequestService;

/** "Add a missing game" requests (OYN-04). */
@Controller
public class GameRequestController {

    private final GameRequestService requestService;

    public GameRequestController(GameRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping("/games/request")
    public String form(Model model) {
        model.addAttribute("form", new GameRequestForm("", "", ""));
        return "catalog/request-form";
    }

    @PostMapping("/games/request")
    public String submit(@Valid @ModelAttribute("form") GameRequestForm form, BindingResult result,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        if (!result.hasErrors()) {
            try {
                requestService.submit(user.id(), form);
                return "redirect:/games/request/thanks";
            } catch (DuplicateGameException e) {
                model.addAttribute("duplicateSlug", e.getSlug());
                model.addAttribute("duplicateName", e.getName());
            } catch (CatalogException e) {
                switch (e.getReason()) {
                    case REQUEST_LIMIT_REACHED -> model.addAttribute("limitReached", true);
                    case INVALID_LINKS -> result.rejectValue("links", "validation.links.invalid");
                    default -> throw e;
                }
            }
        }
        return "catalog/request-form";
    }

    @GetMapping("/games/request/thanks")
    public String thanks() {
        return "catalog/request-done";
    }

    @GetMapping("/games/requests/mine")
    public String mine(@AuthenticationPrincipal CurrentUser user, Model model) {
        model.addAttribute("requests", requestService.mine(user.id()));
        return "catalog/my-requests";
    }
}

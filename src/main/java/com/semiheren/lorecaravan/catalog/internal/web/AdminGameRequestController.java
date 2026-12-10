package com.semiheren.lorecaravan.catalog.internal.web;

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

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.internal.dto.RejectForm;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameRequestService;

/** Admin: pending game requests. Approval is the "new game" form prefilled from the request. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminGameRequestController {

    private final AdminGameRequestService requestService;

    public AdminGameRequestController(AdminGameRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping("/admin/game-requests")
    public String list(Model model) {
        model.addAttribute("requests", requestService.pending());
        return "admin/game-requests";
    }

    @PostMapping("/admin/game-requests/{id}/reject")
    public String reject(@PathVariable long id, @Valid @ModelAttribute("form") RejectForm form,
            BindingResult result, @AuthenticationPrincipal CurrentUser admin, Model model) {
        if (result.hasErrors()) {
            model.addAttribute("requests", requestService.pending());
            model.addAttribute("rejectError", true);
            return "admin/game-requests";
        }
        try {
            requestService.reject(id, form, admin.id());
        } catch (CatalogException e) {
            if (e.getReason() != CatalogException.Reason.REQUEST_NOT_PENDING) {
                throw e;
            }
        }
        return "redirect:/admin/game-requests";
    }
}

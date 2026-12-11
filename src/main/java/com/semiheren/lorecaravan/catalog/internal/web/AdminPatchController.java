package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.validation.Valid;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import com.semiheren.lorecaravan.catalog.internal.dto.PatchForm;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameService;
import com.semiheren.lorecaravan.catalog.internal.service.PatchService;

/** Admin: patches of a game. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminPatchController {

    private final PatchService patchService;
    private final AdminGameService gameService;

    public AdminPatchController(PatchService patchService, AdminGameService gameService) {
        this.patchService = patchService;
        this.gameService = gameService;
    }

    @GetMapping("/admin/games/{id}/patches")
    public String list(@PathVariable long id, Model model) {
        model.addAttribute("form", new PatchForm("", "", null));
        return view(id, model);
    }

    @PostMapping("/admin/games/{id}/patches")
    public String add(@PathVariable long id, @Valid @ModelAttribute("form") PatchForm form, BindingResult result,
            Model model) {
        if (!result.hasErrors()) {
            try {
                patchService.add(id, form);
                return "redirect:/admin/games/" + id + "/patches";
            } catch (CatalogException e) {
                if (e.getReason() == CatalogException.Reason.PATCH_VERSION_TAKEN) {
                    result.rejectValue("version", "validation.patch.version.taken");
                } else {
                    throw e;
                }
            }
        }
        return view(id, model);
    }

    @PostMapping("/admin/games/{id}/patches/{patchId}/delete")
    public String delete(@PathVariable long id, @PathVariable long patchId, Model model) {
        try {
            patchService.delete(id, patchId);
        } catch (DataIntegrityViolationException e) {
            // Builds or recipes reference the patch (the transaction was rolled back by the service proxy).
            model.addAttribute("form", new PatchForm("", "", null));
            model.addAttribute("inUse", true);
            return view(id, model);
        }
        return "redirect:/admin/games/" + id + "/patches";
    }

    private String view(long id, Model model) {
        model.addAttribute("game", gameService.getHeader(id));
        model.addAttribute("patches", patchService.list(id));
        return "admin/patches";
    }
}

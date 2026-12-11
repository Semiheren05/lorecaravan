package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import com.semiheren.lorecaravan.catalog.internal.dto.ClassForm;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameService;
import com.semiheren.lorecaravan.catalog.internal.service.ClassService;

/** Admin: character classes of a game. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminClassController {

    private static final Logger log = LoggerFactory.getLogger(AdminClassController.class);

    private final ClassService classService;
    private final AdminGameService gameService;

    public AdminClassController(ClassService classService, AdminGameService gameService) {
        this.classService = classService;
        this.gameService = gameService;
    }

    @GetMapping("/admin/games/{id}/classes")
    public String list(@PathVariable long id, Model model) {
        model.addAttribute("form", new ClassForm());
        return view(id, model);
    }

    @PostMapping("/admin/games/{id}/classes")
    public String add(@PathVariable long id, @Valid @ModelAttribute("form") ClassForm form, BindingResult result,
            Model model) {
        if (!result.hasErrors()) {
            try {
                classService.add(id, form);
                return "redirect:/admin/games/" + id + "/classes";
            } catch (CatalogException e) {
                if (e.getReason() == CatalogException.Reason.SLUG_TAKEN) {
                    result.rejectValue("slug", "validation.class.slug.taken");
                } else {
                    throw e;
                }
            }
        }
        return view(id, model);
    }

    @PostMapping("/admin/games/{id}/classes/{classId}/delete")
    public String delete(@PathVariable long id, @PathVariable long classId, Model model) {
        try {
            classService.delete(id, classId);
        } catch (DataIntegrityViolationException e) {
            log.warn("Class {} of game {} is in use and cannot be deleted", classId, id);
            model.addAttribute("form", new ClassForm());
            model.addAttribute("inUse", true);
            return view(id, model);
        }
        return "redirect:/admin/games/" + id + "/classes";
    }

    private String view(long id, Model model) {
        model.addAttribute("game", gameService.getHeader(id));
        model.addAttribute("classes", classService.list(id));
        return "admin/classes";
    }
}

package com.semiheren.lorecaravan.catalog.internal.web;

import java.util.Set;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameEdit;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameRequestResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameForm;
import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameRequestService;
import com.semiheren.lorecaravan.catalog.internal.service.AdminGameService;
import com.semiheren.lorecaravan.shared.media.InvalidMediaException;

/** Admin: game list, create/edit, publish and cover upload. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminGameController {

    private static final Set<String> COVER_ERRORS = Set.of("media.error.empty", "media.error.toolarge",
            "media.error.type", "media.error.unreadable", "media.error.dimensions");

    private final AdminGameService gameService;
    private final AdminGameRequestService requestService;

    public AdminGameController(AdminGameService gameService, AdminGameRequestService requestService) {
        this.gameService = gameService;
        this.requestService = requestService;
    }

    @GetMapping("/admin/games")
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
            Model model) {
        model.addAttribute("q", q);
        model.addAttribute("games", gameService.list(q, page));
        return "admin/games";
    }

    @GetMapping("/admin/games/new")
    public String newForm(@RequestParam(required = false) Long requestId, Model model) {
        GameForm form = GameForm.empty();
        if (requestId != null) {
            AdminGameRequestResponse request;
            try {
                request = requestService.getPending(requestId);
            } catch (CatalogException e) {
                return "redirect:/admin/game-requests";
            }
            form = requestService.prefill(request);
            model.addAttribute("requestInfo", request);
        }
        model.addAttribute("form", form);
        model.addAttribute("requestId", requestId);
        addOptions(model);
        return "admin/game-form";
    }

    @PostMapping("/admin/games")
    public String create(@Valid @ModelAttribute("form") GameForm form, BindingResult result,
            @RequestParam(required = false) Long requestId, @AuthenticationPrincipal CurrentUser admin, Model model) {
        if (!result.hasErrors()) {
            try {
                long id = gameService.create(form, requestId, admin.id());
                return "redirect:/admin/games/" + id + "/edit?saved=true";
            } catch (CatalogException e) {
                switch (e.getReason()) {
                    case SLUG_TAKEN -> result.rejectValue("slug", "validation.slug.taken");
                    case REQUEST_NOT_PENDING -> model.addAttribute("requestNotPending", true);
                    default -> throw e;
                }
            }
        }
        if (requestId != null) {
            try {
                model.addAttribute("requestInfo", requestService.getPending(requestId));
            } catch (CatalogException e) {
                model.addAttribute("requestNotPending", true);
            }
        }
        model.addAttribute("requestId", requestId);
        addOptions(model);
        return "admin/game-form";
    }

    @GetMapping("/admin/games/{id}/edit")
    public String edit(@PathVariable long id, @RequestParam(required = false) String coverError,
            @RequestParam(required = false) String saved, Model model) {
        AdminGameEdit edit = gameService.getEdit(id);
        model.addAttribute("game", edit.game());
        model.addAttribute("form", edit.form());
        model.addAttribute("genres", edit.genres());
        model.addAttribute("platforms", edit.platforms());
        model.addAttribute("saved", saved != null);
        model.addAttribute("coverError", coverError != null && COVER_ERRORS.contains(coverError) ? coverError : null);
        return "admin/game-form";
    }

    @PostMapping("/admin/games/{id}")
    public String update(@PathVariable long id, @Valid @ModelAttribute("form") GameForm form, BindingResult result,
            Model model) {
        if (!result.hasErrors()) {
            try {
                gameService.update(id, form);
                return "redirect:/admin/games/" + id + "/edit?saved=true";
            } catch (CatalogException e) {
                if (e.getReason() == CatalogException.Reason.SLUG_TAKEN) {
                    result.rejectValue("slug", "validation.slug.taken");
                } else {
                    throw e;
                }
            }
        }
        model.addAttribute("game", gameService.getHeader(id));
        addOptions(model);
        return "admin/game-form";
    }

    @PostMapping("/admin/games/{id}/publish")
    public String publish(@PathVariable long id) {
        gameService.setStatus(id, GameStatus.PUBLISHED);
        return "redirect:/admin/games/" + id + "/edit?saved=true";
    }

    @PostMapping("/admin/games/{id}/unpublish")
    public String unpublish(@PathVariable long id) {
        gameService.setStatus(id, GameStatus.DRAFT);
        return "redirect:/admin/games/" + id + "/edit?saved=true";
    }

    @PostMapping("/admin/games/{id}/cover")
    public String cover(@PathVariable long id, @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CurrentUser admin) {
        try {
            gameService.replaceCover(id, file, admin.id());
        } catch (InvalidMediaException e) {
            return "redirect:/admin/games/" + id + "/edit?coverError=" + e.getMessageKey();
        }
        return "redirect:/admin/games/" + id + "/edit?saved=true";
    }


    private void addOptions(Model model) {
        model.addAttribute("genres", gameService.genreOptions());
        model.addAttribute("platforms", gameService.platformOptions());
    }
}

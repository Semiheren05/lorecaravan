package com.semiheren.lorecaravan.wiki.internal.web;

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

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.internal.dto.EditFormView;
import com.semiheren.lorecaravan.wiki.internal.dto.SubmitResult;
import com.semiheren.lorecaravan.wiki.internal.dto.WikiEditForm;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiException;
import com.semiheren.lorecaravan.wiki.internal.exception.WikiValidationException;
import com.semiheren.lorecaravan.wiki.internal.service.WikiEditService;

/** Create, edit, revert, lock and delete flows of wiki pages (all need a signed-in user). */
@Controller
public class WikiEditController {

    private final WikiEditService editService;

    public WikiEditController(WikiEditService editService) {
        this.editService = editService;
    }

    @GetMapping("/games/{slug}/wiki/new")
    public String newForm(@PathVariable String slug, @RequestParam(name = "title", required = false) String title,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        EditFormView view = editService.newForm(slug, title, user);
        if (view.existingPageSlug() != null) {
            return "redirect:/games/" + slug + "/wiki/" + view.existingPageSlug() + "/edit";
        }
        return formView(model, view, "/games/" + slug + "/wiki/new", false);
    }

    @PostMapping("/games/{slug}/wiki/new")
    public String create(@PathVariable String slug, @Valid @ModelAttribute("form") WikiEditForm form,
            BindingResult result, @AuthenticationPrincipal CurrentUser user, Model model) {
        if (!result.hasErrors()) {
            try {
                return redirectAfterSave(editService.create(slug, user, form));
            } catch (WikiValidationException e) {
                reject(result, e);
            }
        }
        return formView(model, editService.redisplay(slug, null, user, form), "/games/" + slug + "/wiki/new", false);
    }

    @GetMapping("/games/{slug}/wiki/{pageSlug}/edit")
    public String editForm(@PathVariable String slug, @PathVariable String pageSlug,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        return formView(model, editService.editForm(slug, pageSlug, user), editAction(slug, pageSlug), true);
    }

    @PostMapping("/games/{slug}/wiki/{pageSlug}/edit")
    public String edit(@PathVariable String slug, @PathVariable String pageSlug,
            @Valid @ModelAttribute("form") WikiEditForm form, BindingResult result,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        if (!result.hasErrors()) {
            try {
                return redirectAfterSave(editService.edit(slug, pageSlug, user, form));
            } catch (WikiValidationException e) {
                reject(result, e);
            }
        }
        return formView(model, editService.redisplay(slug, pageSlug, user, form), editAction(slug, pageSlug), true);
    }

    @PreAuthorize("hasAnyRole('EDITOR', 'MODERATOR', 'ADMIN')")
    @PostMapping("/games/{slug}/wiki/{pageSlug}/revert/{revisionId}")
    public String revert(@PathVariable String slug, @PathVariable String pageSlug, @PathVariable String revisionId,
            @AuthenticationPrincipal CurrentUser user) {
        long id = parseId(revisionId);
        try {
            SubmitResult result = editService.revert(slug, pageSlug, id, user);
            return "redirect:" + result.pageUrl() + "?notice=reverted";
        } catch (WikiException e) {
            return "redirect:/games/" + slug + "/wiki/" + pageSlug + "/history?notice=nochange";
        }
    }

    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    @PostMapping("/games/{slug}/wiki/{pageSlug}/lock")
    public String lock(@PathVariable String slug, @PathVariable String pageSlug,
            @AuthenticationPrincipal CurrentUser user) {
        return "redirect:" + editService.setLocked(slug, pageSlug, true, user) + "?notice=locked";
    }

    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    @PostMapping("/games/{slug}/wiki/{pageSlug}/unlock")
    public String unlock(@PathVariable String slug, @PathVariable String pageSlug,
            @AuthenticationPrincipal CurrentUser user) {
        return "redirect:" + editService.setLocked(slug, pageSlug, false, user) + "?notice=unlocked";
    }

    @PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
    @PostMapping("/games/{slug}/wiki/{pageSlug}/delete")
    public String delete(@PathVariable String slug, @PathVariable String pageSlug,
            @AuthenticationPrincipal CurrentUser user) {
        return "redirect:" + editService.delete(slug, pageSlug, user) + "?notice=deleted";
    }

    private static String redirectAfterSave(SubmitResult result) {
        return "redirect:" + result.pageUrl() + "?notice=" + (result.published() ? "published" : "submitted");
    }

    private static String editAction(String slug, String pageSlug) {
        return "/games/" + slug + "/wiki/" + pageSlug + "/edit";
    }

    private static void reject(BindingResult result, WikiValidationException e) {
        e.getErrors().forEach((field, key) -> {
            if (field.isEmpty()) {
                result.reject(key);
            } else {
                result.rejectValue(field, key);
            }
        });
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new NotFoundException("Revision not found");
        }
    }

    private static String formView(Model model, EditFormView view, String action, boolean editing) {
        model.addAttribute("form", view.form());
        model.addAttribute("view", view);
        model.addAttribute("game", view.game());
        model.addAttribute("formAction", action);
        model.addAttribute("editing", editing);
        return "wiki/form";
    }
}

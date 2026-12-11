package com.semiheren.lorecaravan.build.internal.web;

import java.util.Locale;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import jakarta.validation.Valid;

import org.springframework.context.MessageSource;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.internal.dto.ContentRef;
import com.semiheren.lorecaravan.build.internal.dto.FormOptions;
import com.semiheren.lorecaravan.build.internal.dto.ListRequest;
import com.semiheren.lorecaravan.build.internal.dto.RecipeDetailResponse;
import com.semiheren.lorecaravan.build.internal.dto.RecipeForm;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;
import com.semiheren.lorecaravan.build.internal.service.RecipeCommandService;
import com.semiheren.lorecaravan.build.internal.service.RecipeQueryService;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** Recipes: the second sub-section of the builds tab. */
@Controller
public class RecipeController {

    private final RecipeQueryService queryService;
    private final RecipeCommandService commandService;
    private final MessageSource messages;

    public RecipeController(RecipeQueryService queryService, RecipeCommandService commandService,
            MessageSource messages) {
        this.messages = messages;
        this.queryService = queryService;
        this.commandService = commandService;
    }

    @GetMapping("/games/{slug}/recipes")
    public String list(@PathVariable String slug, @ModelAttribute("query") ListRequest query,
            HttpServletRequest request, HttpServletResponse response, Model model, Locale locale) {
        var list = queryService.list(slug, query);
        model.addAttribute("list", list);
        model.addAttribute("game", list.game());
        model.addAttribute("section", "recipes");
        model.addAttribute("metaDescription", messages.getMessage("recipe.meta.list", new Object[] {list.game().name()}, locale));
        boolean fragment = HtmxRequests.wantsFragment(request);
        model.addAttribute("htmxFragment", fragment);
        HtmxRequests.markVaryOnHtmx(response);
        return fragment ? "build/recipes :: tabContent" : "build/recipes";
    }

    @GetMapping("/games/{slug}/recipes/{idSlug}")
    public ModelAndView detail(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user) {
        ContentPaths.IdSlug path = ContentPaths.parse(idSlug);
        RecipeDetailResponse recipe = queryService.detail(slug, path.id(), user);
        if (!recipe.slug().equals(path.slug())) {
            return ContentPaths.permanentRedirect(recipe.url());
        }
        ModelAndView mav = new ModelAndView("build/recipe");
        mav.addObject("recipe", recipe);
        mav.addObject("game", recipe.game());
        mav.addObject("section", "recipes");
        mav.addObject("metaDescription", recipe.metaDescription());
        mav.addObject("engage", recipe.engage());
        mav.addObject("canVote", recipe.canVote());
        mav.addObject("nextUrl", recipe.url());
        return mav;
    }

    @GetMapping("/games/{slug}/recipes/new")
    public String newForm(@PathVariable String slug, Model model) {
        FormOptions options = commandService.options(slug);
        RecipeForm form = new RecipeForm();
        form.setPatchId(options.defaultPatchId());
        return formView(model, options, form, "/games/" + slug + "/recipes/new", false);
    }

    @PostMapping("/games/{slug}/recipes/new")
    public String create(@PathVariable String slug, @Valid @ModelAttribute("form") RecipeForm form,
            BindingResult result, @RequestParam MultiValueMap<String, String> params,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        form.readRows(params);
        if (!result.hasErrors()) {
            try {
                ContentRef ref = commandService.create(slug, user, form);
                return "redirect:" + ref.url();
            } catch (ContentValidationException e) {
                e.getErrors().forEach(result::rejectValue);
            }
        }
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/recipes/new", false);
    }

    @GetMapping("/games/{slug}/recipes/{idSlug}/edit")
    public String editForm(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        long id = ContentPaths.parseId(idSlug);
        RecipeForm form = commandService.editForm(slug, id, user);
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/recipes/" + id + "/edit",
                true);
    }

    @PostMapping("/games/{slug}/recipes/{idSlug}/edit")
    public String update(@PathVariable String slug, @PathVariable String idSlug,
            @Valid @ModelAttribute("form") RecipeForm form, BindingResult result,
            @RequestParam MultiValueMap<String, String> params, @AuthenticationPrincipal CurrentUser user,
            Model model) {
        long id = ContentPaths.parseId(idSlug);
        form.readRows(params);
        if (!result.hasErrors()) {
            try {
                ContentRef ref = commandService.update(slug, id, user, form);
                return "redirect:" + ref.url();
            } catch (ContentValidationException e) {
                e.getErrors().forEach(result::rejectValue);
            }
        }
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/recipes/" + id + "/edit",
                true);
    }

    @PostMapping("/games/{slug}/recipes/{idSlug}/delete")
    public String delete(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user) {
        commandService.delete(slug, ContentPaths.parseId(idSlug), user);
        return "redirect:/games/" + slug + "/recipes";
    }

    private String formView(Model model, FormOptions options, RecipeForm form, String action, boolean editing) {
        model.addAttribute("form", form);
        model.addAttribute("options", options);
        model.addAttribute("game", options.game());
        model.addAttribute("section", "recipes");
        model.addAttribute("formAction", action);
        model.addAttribute("editing", editing);
        return "build/recipe-form";
    }
}

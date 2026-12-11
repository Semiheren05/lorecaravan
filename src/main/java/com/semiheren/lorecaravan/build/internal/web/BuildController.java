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
import com.semiheren.lorecaravan.build.internal.dto.BuildDetailResponse;
import com.semiheren.lorecaravan.build.internal.dto.BuildForm;
import com.semiheren.lorecaravan.build.internal.dto.ContentRef;
import com.semiheren.lorecaravan.build.internal.dto.ListRequest;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;
import com.semiheren.lorecaravan.build.internal.service.BuildCommandService;
import com.semiheren.lorecaravan.build.internal.service.BuildQueryService;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** The builds tab of a game page: list, detail and the create/edit/delete flows. */
@Controller
public class BuildController {

    private final BuildQueryService queryService;
    private final BuildCommandService commandService;
    private final MessageSource messages;

    public BuildController(BuildQueryService queryService, BuildCommandService commandService,
            MessageSource messages) {
        this.messages = messages;
        this.queryService = queryService;
        this.commandService = commandService;
    }

    @GetMapping("/games/{slug}/builds")
    public String list(@PathVariable String slug, @ModelAttribute("query") ListRequest query,
            HttpServletRequest request, HttpServletResponse response, Model model, Locale locale) {
        var list = queryService.list(slug, query);
        model.addAttribute("list", list);
        model.addAttribute("game", list.game());
        model.addAttribute("section", "builds");
        model.addAttribute("metaDescription", messages.getMessage("build.meta.list", new Object[] {list.game().name()}, locale));
        boolean fragment = HtmxRequests.wantsFragment(request);
        model.addAttribute("htmxFragment", fragment);
        HtmxRequests.markVaryOnHtmx(response);
        return fragment ? "build/builds :: tabContent" : "build/builds";
    }

    @GetMapping("/games/{slug}/builds/{idSlug}")
    public ModelAndView detail(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user, HttpServletResponse response) {
        ContentPaths.IdSlug path = ContentPaths.parse(idSlug);
        BuildDetailResponse build = queryService.detail(slug, path.id(), user);
        if (!build.slug().equals(path.slug())) {
            return ContentPaths.permanentRedirect(build.url());
        }
        ModelAndView mav = new ModelAndView("build/build");
        mav.addObject("build", build);
        mav.addObject("game", build.game());
        mav.addObject("section", "builds");
        mav.addObject("metaDescription", build.metaDescription());
        mav.addObject("engage", build.engage());
        mav.addObject("canVote", build.canVote());
        mav.addObject("nextUrl", build.url());
        return mav;
    }

    @GetMapping("/games/{slug}/builds/new")
    public String newForm(@PathVariable String slug, Model model) {
        var options = commandService.options(slug);
        BuildForm form = new BuildForm();
        form.setPatchId(options.defaultPatchId());
        form.setPlaystyle("PVE");
        return formView(model, options, form, "/games/" + slug + "/builds/new", false);
    }

    @PostMapping("/games/{slug}/builds/new")
    public String create(@PathVariable String slug, @Valid @ModelAttribute("form") BuildForm form,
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
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/builds/new", false);
    }

    @GetMapping("/games/{slug}/builds/{idSlug}/edit")
    public String editForm(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user, Model model) {
        long id = ContentPaths.parseId(idSlug);
        BuildForm form = commandService.editForm(slug, id, user);
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/builds/" + id + "/edit", true);
    }

    @PostMapping("/games/{slug}/builds/{idSlug}/edit")
    public String update(@PathVariable String slug, @PathVariable String idSlug,
            @Valid @ModelAttribute("form") BuildForm form, BindingResult result,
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
        return formView(model, commandService.options(slug), form, "/games/" + slug + "/builds/" + id + "/edit", true);
    }

    @PostMapping("/games/{slug}/builds/{idSlug}/delete")
    public String delete(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user) {
        commandService.delete(slug, ContentPaths.parseId(idSlug), user);
        return "redirect:/games/" + slug + "/builds";
    }

    @PostMapping("/games/{slug}/builds/{idSlug}/outdated")
    public String outdated(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user) {
        return "redirect:" + commandService.setOutdated(slug, ContentPaths.parseId(idSlug), user, true).url();
    }

    @PostMapping("/games/{slug}/builds/{idSlug}/current")
    public String current(@PathVariable String slug, @PathVariable String idSlug,
            @AuthenticationPrincipal CurrentUser user) {
        return "redirect:" + commandService.setOutdated(slug, ContentPaths.parseId(idSlug), user, false).url();
    }

    private String formView(Model model, com.semiheren.lorecaravan.build.internal.dto.FormOptions options,
            BuildForm form, String action, boolean editing) {
        model.addAttribute("form", form);
        model.addAttribute("options", options);
        model.addAttribute("game", options.game());
        model.addAttribute("section", "builds");
        model.addAttribute("formAction", action);
        model.addAttribute("editing", editing);
        return "build/build-form";
    }
}

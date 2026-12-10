package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.catalog.internal.dto.GameListRequest;
import com.semiheren.lorecaravan.catalog.internal.dto.GamePageResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameTab;
import com.semiheren.lorecaravan.catalog.internal.service.GameQueryService;

/** Public game list and game pages with their tabs. */
@Controller
public class GameController {

    private final GameQueryService gameQueryService;

    public GameController(GameQueryService gameQueryService) {
        this.gameQueryService = gameQueryService;
    }

    @GetMapping("/games")
    public String list(@ModelAttribute("query") GameListRequest query, Model model) {
        model.addAttribute("list", gameQueryService.list(query));
        return "catalog/games";
    }

    @GetMapping("/games/{slug}")
    public String overview(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        return tab(slug, GameTab.OVERVIEW, user, request, response, model);
    }

    @GetMapping("/games/{slug}/builds")
    public String builds(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        return tab(slug, GameTab.BUILDS, user, request, response, model);
    }

    @GetMapping("/games/{slug}/wiki")
    public String wiki(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        return tab(slug, GameTab.WIKI, user, request, response, model);
    }

    @GetMapping("/games/{slug}/discussion")
    public String discussion(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        return tab(slug, GameTab.DISCUSSION, user, request, response, model);
    }

    @GetMapping("/games/{slug}/similar")
    public String similar(@PathVariable String slug, @AuthenticationPrincipal CurrentUser user,
            HttpServletRequest request, HttpServletResponse response, Model model) {
        return tab(slug, GameTab.SIMILAR, user, request, response, model);
    }

    private String tab(String slug, GameTab tab, CurrentUser user, HttpServletRequest request,
            HttpServletResponse response, Model model) {
        boolean admin = user != null && user.hasRole("ADMIN");
        GamePageResponse game = gameQueryService.getGamePage(slug, tab, user == null ? null : user.id(), admin);
        model.addAttribute("game", game);
        model.addAttribute("tab", tab.key());
        model.addAttribute("metaDescription", game.metaDescription());
        model.addAttribute("tabs", GameTab.values());
        boolean fragment = HtmxRequests.wantsFragment(request);
        model.addAttribute("htmxFragment", fragment);
        HtmxRequests.markVaryOnHtmx(response);
        return fragment ? "catalog/game :: tabContent" : "catalog/game";
    }
}

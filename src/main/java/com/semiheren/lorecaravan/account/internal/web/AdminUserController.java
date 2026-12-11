package com.semiheren.lorecaravan.account.internal.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.service.AdminUserService;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.web.PageParams;

/** Admin: users and their roles. */
@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService userService;

    public AdminUserController(AdminUserService userService) {
        this.userService = userService;
    }

    @GetMapping("/admin/users")
    public String list(@RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "saved", required = false) String saved, @AuthenticationPrincipal CurrentUser admin,
            Model model) {
        model.addAttribute("users", userService.search(q, page, admin.id()));
        model.addAttribute("roles", AdminUserService.ASSIGNABLE_ROLES);
        model.addAttribute("saved", "true".equals(saved));
        return "admin/users";
    }

    /** {@code action} is "grant" or "revoke"; {@code q} and {@code page} only bring the admin back to the same list. */
    @PostMapping("/admin/users/{id}/roles")
    public String changeRole(@PathVariable long id, @RequestParam("role") String role,
            @RequestParam("action") String action, @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "page", required = false) String page, @AuthenticationPrincipal CurrentUser admin) {
        if (!"grant".equals(action) && !"revoke".equals(action)) {
            throw new BadRequestException("Unknown action");
        }
        userService.changeRole(admin.id(), id, role, "grant".equals(action));
        UriComponentsBuilder target = UriComponentsBuilder.fromPath("/admin/users").queryParam("saved", "true");
        if (StringUtils.hasText(q)) {
            target.queryParam("q", q.strip());
        }
        int pageNo = PageParams.page(page);
        if (pageNo > 0) {
            target.queryParam("page", pageNo);
        }
        return "redirect:" + target.encode().build().toUriString();
    }
}

package com.semiheren.lorecaravan.catalog.internal.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.semiheren.lorecaravan.catalog.internal.service.AdminGameService;

@Controller
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminGameService adminGameService;

    public AdminController(AdminGameService adminGameService) {
        this.adminGameService = adminGameService;
    }

    @GetMapping("/admin")
    public String dashboard(Model model) {
        model.addAttribute("stats", adminGameService.dashboard());
        return "admin/index";
    }
}

package com.semiheren.lorecaravan.account.internal.web;

import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.account.internal.dto.EmailRequest;
import com.semiheren.lorecaravan.account.internal.dto.ResetPasswordRequest;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.service.PasswordResetService;

/** Forgot-password and reset-password pages. */
@Controller
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/forgot-password")
    public String forgotForm(Model model) {
        model.addAttribute("form", new EmailRequest(""));
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String forgot(@Valid @ModelAttribute("form") EmailRequest form, BindingResult result, Model model) {
        if (result.hasErrors()) {
            return "forgot-password";
        }
        passwordResetService.requestReset(form.email());
        model.addAttribute("submitted", true);
        return "forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetForm(@RequestParam(required = false) String token, Model model) {
        if (!passwordResetService.isResetTokenValid(token)) {
            return "reset-password-invalid";
        }
        model.addAttribute("form", new ResetPasswordRequest(token, "", ""));
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String reset(@Valid @ModelAttribute("form") ResetPasswordRequest form, BindingResult result) {
        if (result.hasErrors()) {
            return "reset-password";
        }
        try {
            passwordResetService.resetPassword(form);
        } catch (AccountException e) {
            return "reset-password-invalid";
        }
        return "redirect:/login?reset";
    }
}

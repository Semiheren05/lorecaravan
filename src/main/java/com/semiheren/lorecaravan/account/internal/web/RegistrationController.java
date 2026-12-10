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
import com.semiheren.lorecaravan.account.internal.dto.RegisterRequest;
import com.semiheren.lorecaravan.account.internal.dto.RegistrationResponse;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.service.RegistrationService;

/** Sign-up, e-mail verification and resend-verification pages. */
@Controller
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("form", new RegisterRequest("", "", "", "", Boolean.FALSE));
        return "register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterRequest form, BindingResult result, Model model) {
        if (!result.hasErrors()) {
            try {
                RegistrationResponse response = registrationService.register(form);
                model.addAttribute("email", response.email());
                return "register-done";
            } catch (AccountException e) {
                switch (e.getReason()) {
                    case USERNAME_TAKEN -> result.rejectValue("username", "validation.username.taken");
                    default -> throw e;
                }
            }
        }
        return "register";
    }

    /** Only shows a confirmation page: GET must not consume the token (mail scanners and prefetchers follow links). */
    @GetMapping("/verify-email")
    public String verifyEmailConfirm(@RequestParam(required = false) String token, Model model) {
        if (registrationService.isVerificationTokenUsable(token)) {
            model.addAttribute("token", token);
            return "verify-email-confirm";
        }
        model.addAttribute("verified", false);
        return "verify-email";
    }

    @PostMapping("/verify-email")
    public String verifyEmail(@RequestParam(required = false) String token, Model model) {
        model.addAttribute("verified", registrationService.verifyEmail(token));
        return "verify-email";
    }

    @GetMapping("/resend-verification")
    public String resendForm(Model model) {
        model.addAttribute("form", new EmailRequest(""));
        return "resend-verification";
    }

    @PostMapping("/resend-verification")
    public String resend(@Valid @ModelAttribute("form") EmailRequest form, BindingResult result, Model model) {
        if (result.hasErrors()) {
            return "resend-verification";
        }
        registrationService.resendVerification(form.email());
        model.addAttribute("submitted", true);
        return "resend-verification";
    }
}

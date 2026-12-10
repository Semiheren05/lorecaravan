package com.semiheren.lorecaravan.account.internal.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.dto.AuthSession;
import com.semiheren.lorecaravan.account.internal.dto.LoginRequest;
import com.semiheren.lorecaravan.account.internal.exception.AccountException;
import com.semiheren.lorecaravan.account.internal.security.AuthCookies;
import com.semiheren.lorecaravan.account.internal.security.RedirectTargets;
import com.semiheren.lorecaravan.account.internal.service.AuthService;

/** Login and logout pages. No business logic: delegates to {@link AuthService}. */
@Controller
public class AuthController {

    private final AuthService authService;
    private final AuthCookies cookies;

    public AuthController(AuthService authService, AuthCookies cookies) {
        this.authService = authService;
        this.cookies = cookies;
    }

    @GetMapping("/login")
    public String loginForm(@RequestParam(required = false) String next, Model model) {
        if (isSignedIn()) {
            return "redirect:" + RedirectTargets.orDefault(next);
        }
        model.addAttribute("form", new LoginRequest("", "", RedirectTargets.isSafe(next) ? next : ""));
        return "login";
    }

    @PostMapping("/login")
    public String login(@Valid @ModelAttribute("form") LoginRequest form, BindingResult result,
            HttpServletResponse response, Model model) {
        if (result.hasErrors()) {
            return failed(form, "login.error.invalid", false, model);
        }
        try {
            AuthSession session = authService.login(form);
            cookies.write(response, session);
            return "redirect:" + RedirectTargets.orDefault(form.next());
        } catch (AccountException e) {
            return switch (e.getReason()) {
                case EMAIL_NOT_VERIFIED -> failed(form, "login.error.unverified", true, model);
                case ACCOUNT_NOT_ACTIVE -> failed(form, "login.error.inactive", false, model);
                default -> failed(form, "login.error.invalid", false, model);
            };
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = AuthCookies.REFRESH, required = false) String refreshToken) {
        authService.logout(refreshToken);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header(HttpHeaders.LOCATION, "/");
        for (String name : new String[] {AuthCookies.ACCESS, AuthCookies.REFRESH}) {
            builder.header(HttpHeaders.SET_COOKIE, cookies.expired(name).toString());
        }
        return builder.build();
    }

    private String failed(LoginRequest form, String messageKey, boolean offerResend, Model model) {
        model.addAttribute("form", new LoginRequest(form.identifier(), "", RedirectTargets.isSafe(form.next())
                ? form.next() : ""));
        model.addAttribute("errorKey", messageKey);
        model.addAttribute("offerResend", offerResend);
        return "login";
    }

    private boolean isSignedIn() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof CurrentUser;
    }
}

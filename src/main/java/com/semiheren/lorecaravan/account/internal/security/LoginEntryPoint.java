package com.semiheren.lorecaravan.account.internal.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/** Anonymous access to a protected resource: HTMX gets 401 + HX-Redirect, browsers a redirect to the login page. */
public class LoginEntryPoint implements AuthenticationEntryPoint {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        if ("true".equalsIgnoreCase(request.getHeader("HX-Request"))) {
            response.setHeader("HX-Redirect", "/login");
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }
        String next = null;
        if (HttpMethod.GET.matches(request.getMethod())) {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            next = request.getQueryString() == null ? path : path + "?" + request.getQueryString();
        }
        response.sendRedirect(request.getContextPath() + RedirectTargets.loginUrlFor(next));
    }
}

package com.semiheren.lorecaravan.account.internal.security;

import java.io.IOException;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.account.internal.dto.RefreshResult;
import com.semiheren.lorecaravan.account.internal.service.AuthService;

/**
 * Authenticates a request from the LC_ACCESS cookie; when it is missing or expired, silently rotates the LC_REFRESH
 * cookie. Invalid cookies are removed and the request continues anonymously. Not a Spring bean on purpose, so that it
 * is only registered inside the security filter chain.
 */
public class JwtCookieAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtCookieAuthenticationFilter.class);

    private final JwtService jwtService;
    private final AuthService authService;
    private final AuthCookies cookies;

    public JwtCookieAuthenticationFilter(JwtService jwtService, AuthService authService, AuthCookies cookies) {
        this.jwtService = jwtService;
        this.authService = authService;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String access = AuthCookies.read(request, AuthCookies.ACCESS);
        String refresh = AuthCookies.read(request, AuthCookies.REFRESH);

        Optional<CurrentUser> identity = access == null ? Optional.empty() : jwtService.parse(access);
        if (identity.isPresent()) {
            authenticate(identity.get());
        } else if (refresh != null && isLogout(request)) {
            // logout revokes the presented refresh token itself; never rotate it silently first
            log.debug("Skipping silent refresh for logout request");
        } else if (refresh != null) {
            RefreshResult result = refreshSafely(refresh);
            switch (result) {
                case RefreshResult.Rotated rotated -> {
                    cookies.write(response, rotated.session());
                    authenticate(rotated.session().user());
                }
                // a parallel request already rotated the token: identify only, never touch the cookies
                case RefreshResult.Grace grace -> authenticate(grace.user());
                case RefreshResult.Invalid invalid -> cookies.clear(response);
            }
        } else if (access != null) {
            cookies.clear(response, AuthCookies.ACCESS);
        }
        chain.doFilter(request, response);
    }

    private static boolean isLogout(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && "/logout".equals(request.getRequestURI());
    }

    private RefreshResult refreshSafely(String refresh) {
        try {
            return authService.refresh(refresh);
        } catch (RuntimeException e) {
            log.error("Refresh token rotation failed", e);
            return new RefreshResult.Invalid();
        }
    }

    private void authenticate(CurrentUser user) {
        var authorities = user.roles().stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
    }
}

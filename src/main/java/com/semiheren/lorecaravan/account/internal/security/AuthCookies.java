package com.semiheren.lorecaravan.account.internal.security;

import java.time.Duration;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.account.internal.dto.AuthSession;

/** Reads and writes the LC_ACCESS and LC_REFRESH cookies. */
@Component
public class AuthCookies {

    public static final String ACCESS = "LC_ACCESS";
    public static final String REFRESH = "LC_REFRESH";
    public static final Duration REFRESH_TTL = Duration.ofDays(14);

    private final LoreSecurityProperties properties;

    public AuthCookies(LoreSecurityProperties properties) {
        this.properties = properties;
    }

    public void write(HttpServletResponse response, AuthSession session) {
        add(response, build(ACCESS, session.accessToken(), JwtService.ACCESS_TTL));
        add(response, build(REFRESH, session.refreshToken(), REFRESH_TTL));
    }

    public void clear(HttpServletResponse response) {
        add(response, build(ACCESS, "", Duration.ZERO));
        add(response, build(REFRESH, "", Duration.ZERO));
    }

    public void clear(HttpServletResponse response, String name) {
        add(response, build(name, "", Duration.ZERO));
    }

    public static String read(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /** A cookie that makes the browser delete {@code name}. */
    public ResponseCookie expired(String name) {
        return build(name, "", Duration.ZERO);
    }

    private ResponseCookie build(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    private void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}

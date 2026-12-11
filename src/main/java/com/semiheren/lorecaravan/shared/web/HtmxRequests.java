package com.semiheren.lorecaravan.shared.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;

/** Helpers for HTMX content negotiation. */
public final class HtmxRequests {

    private HtmxRequests() {
    }

    /** True for HTMX requests that want a fragment (history restore requests need the full page). */
    public static boolean wantsFragment(HttpServletRequest request) {
        return "true".equalsIgnoreCase(request.getHeader("HX-Request"))
                && request.getHeader("HX-History-Restore-Request") == null;
    }

    /** The response differs by HX-Request: caches must not mix the full page and the fragment. */
    public static void markVaryOnHtmx(HttpServletResponse response) {
        response.addHeader(HttpHeaders.VARY, "HX-Request");
        response.addHeader(HttpHeaders.VARY, "HX-History-Restore-Request");
    }
}

package com.semiheren.lorecaravan.catalog.internal.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;

/** Helpers for HTMX content negotiation. */
final class HtmxRequests {

    private HtmxRequests() {
    }

    /**
     * True when only a fragment is wanted. History restore requests (back button after a cache miss) carry
     * HX-Request too but need the full page.
     */
    static boolean wantsFragment(HttpServletRequest request) {
        return "true".equalsIgnoreCase(request.getHeader("HX-Request"))
                && request.getHeader("HX-History-Restore-Request") == null;
    }

    /** The response differs by HX-Request: caches must not mix the full page and the fragment. */
    static void markVaryOnHtmx(HttpServletResponse response) {
        response.addHeader(HttpHeaders.VARY, "HX-Request");
        response.addHeader(HttpHeaders.VARY, "HX-History-Restore-Request");
    }
}

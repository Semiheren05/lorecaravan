package com.semiheren.lorecaravan.engagement.internal.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** Small helpers shared by the engagement controllers. */
final class EngageSupport {

    private EngageSupport() {
    }

    static TargetType type(String path) {
        return TargetType.fromPath(path).orElseThrow(() -> new NotFoundException("Unknown content type"));
    }

    static boolean fragment(HttpServletRequest request) {
        return HtmxRequests.wantsFragment(request);
    }

    /** 303 to the given site-relative URL (non-HTMX fallback after a POST). */
    static ModelAndView redirect(String url) {
        RedirectView redirect = new RedirectView(url, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}

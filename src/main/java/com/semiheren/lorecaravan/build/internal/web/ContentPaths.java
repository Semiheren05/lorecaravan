package com.semiheren.lorecaravan.build.internal.web;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** URL helpers: detail URLs look like {@code /12-my-title} (id first, the slug is only cosmetic). */
final class ContentPaths {

    private static final Pattern ID_SLUG = Pattern.compile("^(\\d{1,18})(?:-(.*))?$");

    record IdSlug(long id, String slug) {
    }

    private ContentPaths() {
    }

    /** Parses {@code {id}-{slug}}; anything else is a 404. */
    static IdSlug parse(String raw) {
        Matcher matcher = ID_SLUG.matcher(raw == null ? "" : raw);
        if (!matcher.matches()) {
            throw new NotFoundException("Invalid content path");
        }
        return new IdSlug(Long.parseLong(matcher.group(1)), matcher.group(2));
    }

    static long parseId(String raw) {
        return parse(raw).id();
    }

    /** 301 to the canonical (site-relative) URL. */
    static ModelAndView permanentRedirect(String url) {
        RedirectView redirect = new RedirectView(url, true);
        redirect.setStatusCode(HttpStatus.MOVED_PERMANENTLY);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}

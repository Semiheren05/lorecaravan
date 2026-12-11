package com.semiheren.lorecaravan.shared.web;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects requests with a NUL character in a parameter (name or value) with 400: PostgreSQL cannot store 0x00 in
 * text columns, so such a value would end as a 500 anywhere it is saved or searched. The content of multipart bodies
 * (uploaded files) is not touched; for them only the query string is checked.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class NulCharacterFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(NulCharacterFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (hasNul(request)) {
            log.info("Request with NUL character rejected: {} {}", request.getMethod(), request.getRequestURI());
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            // same fields as ErrorResponse (timestamp, status, message); written by hand, no controller is involved
            response.getWriter().write("{\"timestamp\":\"" + Instant.now() + "\",\"status\":400,"
                    + "\"message\":\"Request contains an invalid character\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean hasNul(HttpServletRequest request) {
        String query = request.getQueryString();
        if (query != null && (query.indexOf('\u0000') >= 0 || query.toLowerCase().contains("%00"))) {
            return true;
        }
        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/")) {
            return false;
        }
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            if (entry.getKey().indexOf('\u0000') >= 0) {
                return true;
            }
            for (String value : entry.getValue()) {
                if (value != null && value.indexOf('\u0000') >= 0) {
                    return true;
                }
            }
        }
        return false;
    }
}

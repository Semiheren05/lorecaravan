package com.semiheren.lorecaravan.shared.error;

import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

import com.semiheren.lorecaravan.shared.web.HtmxRequests;

/** Maps domain exceptions to an error page for browsers and a standard JSON body for other clients. */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    public Object handleNotFound(NotFoundException ex, HttpServletRequest request, HttpServletResponse response) {
        log.info("Not found: {} {}", request.getRequestURI(), ex.getMessage());
        return respond(HttpStatus.NOT_FOUND, "error/404", ex.getMessage(), request, response);
    }

    @ExceptionHandler(ForbiddenException.class)
    public Object handleForbidden(ForbiddenException ex, HttpServletRequest request, HttpServletResponse response) {
        log.warn("Forbidden: {} {}", request.getRequestURI(), ex.getMessage());
        return respond(HttpStatus.FORBIDDEN, "error/403", ex.getMessage(), request, response);
    }

    @ExceptionHandler(BadRequestException.class)
    public Object handleBadRequest(BadRequestException ex, HttpServletRequest request, HttpServletResponse response) {
        log.info("Bad request: {} {}", request.getRequestURI(), ex.getMessage());
        return respond(HttpStatus.BAD_REQUEST, "error/400", ex.getMessage(), request, response);
    }

    private Object respond(HttpStatus status, String view, String message, HttpServletRequest request,
            HttpServletResponse response) {
        if (HtmxRequests.wantsFragment(request)) {
            // HTMX swaps the short message into the flash area (see app.js: 4xx responses are swapped for it)
            HtmxRequests.markVaryOnHtmx(response);
            response.setHeader("HX-Retarget", "#flash");
            response.setHeader("HX-Reswap", "innerHTML");
            ModelAndView fragment = new ModelAndView("fragments/htmx-error :: error");
            fragment.setStatus(status);
            fragment.addObject("messageKey", "htmx.error." + status.value());
            return fragment;
        }
        String accept = request.getHeader("Accept");
        boolean wantsHtml = accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
        if (wantsHtml) {
            ModelAndView mav = new ModelAndView(view);
            mav.setStatus(status);
            return mav;
        }
        ErrorResponse body = new ErrorResponse(Instant.now(), status.value(), message);
        return ResponseEntity.status(status).body(body);
    }
}

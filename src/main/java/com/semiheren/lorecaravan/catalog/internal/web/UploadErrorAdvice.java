package com.semiheren.lorecaravan.catalog.internal.web;

import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.semiheren.lorecaravan.shared.error.ErrorResponse;

/**
 * An oversized upload is rejected by the multipart layer before any controller method is selected, so it needs an
 * advice. A failed cover upload goes back to the edit page; anything else gets a standard JSON error.
 */
@ControllerAdvice
public class UploadErrorAdvice {

    private final MessageSource messages;

    public UploadErrorAdvice(MessageSource messages) {
        this.messages = messages;
    }

    private static final Pattern COVER_URI = Pattern.compile("^/admin/games/(\\d+)/cover$");

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> tooLarge(HttpServletRequest request) {
        Matcher matcher = COVER_URI.matcher(request.getRequestURI());
        if (matcher.matches()) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER)
                    .header("Location", "/admin/games/" + matcher.group(1) + "/edit?coverError=media.error.toolarge")
                    .build();
        }
        return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                .body(new ErrorResponse(Instant.now(), HttpStatus.CONTENT_TOO_LARGE.value(), messages.getMessage("upload.error.toolarge", null, "Upload too large",
                        LocaleContextHolder.getLocale())));
    }
}

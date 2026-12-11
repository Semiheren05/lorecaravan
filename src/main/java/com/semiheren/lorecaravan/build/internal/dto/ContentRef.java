package com.semiheren.lorecaravan.build.internal.dto;

/** Where a saved item lives (redirect target after create, edit and delete). */
public record ContentRef(long id, String url) {
}

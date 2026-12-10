package com.semiheren.lorecaravan.catalog.internal.dto;

/** Query projection: one genre name of one game (batch-loaded for a whole page of cards). */
public record GenreOfGameRow(Long gameId, String genreName) {
}

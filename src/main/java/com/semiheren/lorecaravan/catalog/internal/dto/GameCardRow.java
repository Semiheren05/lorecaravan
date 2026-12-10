package com.semiheren.lorecaravan.catalog.internal.dto;

/** Query projection of a game card (cover id still unresolved, genres loaded separately). */
public record GameCardRow(Long id, String slug, String name, Long coverMediaId) {
}

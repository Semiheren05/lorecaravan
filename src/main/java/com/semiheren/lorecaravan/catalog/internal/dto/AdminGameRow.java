package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;

import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;

public record AdminGameRow(Long id, String slug, String name, GameStatus status, LocalDate releaseDate) {
}

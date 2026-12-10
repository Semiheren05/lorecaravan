package com.semiheren.lorecaravan.catalog.internal.dto;

import com.semiheren.lorecaravan.catalog.internal.entity.GameStatus;

public record AdminGameResponse(Long id, String slug, String name, GameStatus status, String coverUrl) {
}

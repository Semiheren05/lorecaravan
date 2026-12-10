package com.semiheren.lorecaravan.catalog.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.semiheren.lorecaravan.catalog.internal.validation.ValidLinks;

public record GameRequestForm(
        @NotBlank(message = "{validation.required}")
        @Size(min = 2, max = 200, message = "{validation.game.name.size}")
        String name,

        @ValidLinks
        String links,

        @Size(max = 1000, message = "{validation.note.size}")
        String note) {
}

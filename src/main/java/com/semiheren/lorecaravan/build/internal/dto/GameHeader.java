package com.semiheren.lorecaravan.build.internal.dto;

import java.time.LocalDate;

/** The game a build page belongs to, with its newest patch (null when the game has no patches). */
public record GameHeader(long id, String slug, String name, String currentPatchVersion, LocalDate currentPatchDate) {
}

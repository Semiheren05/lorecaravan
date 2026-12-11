package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;

public record BuildCard(long id, String title, String url, String className, String playstyle, String patchVersion,
        int score, String authorName, Instant createdAt, boolean oldPatch, boolean outdated) {
}

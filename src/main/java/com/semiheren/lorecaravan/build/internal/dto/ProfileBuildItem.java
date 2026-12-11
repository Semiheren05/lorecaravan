package com.semiheren.lorecaravan.build.internal.dto;

import java.time.Instant;

public record ProfileBuildItem(String title, String url, String gameName, String className, int score,
        Instant createdAt) {
}

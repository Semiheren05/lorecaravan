package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.Instant;
import java.util.List;

public record AdminGameRequestResponse(Long id, String name, List<String> links, String note, String requester,
        Instant createdAt) {
}

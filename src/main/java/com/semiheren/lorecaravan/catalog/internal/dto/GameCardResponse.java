package com.semiheren.lorecaravan.catalog.internal.dto;

import java.util.List;

public record GameCardResponse(String slug, String name, String coverUrl, List<String> genres) {
}

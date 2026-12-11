package com.semiheren.lorecaravan.wiki.internal.dto;

import java.util.List;

public record ProfileWikiResponse(String username, long total, List<ProfileWikiItem> items) {
}

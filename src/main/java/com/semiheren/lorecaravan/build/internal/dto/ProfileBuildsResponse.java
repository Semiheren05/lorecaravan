package com.semiheren.lorecaravan.build.internal.dto;

import java.util.List;

public record ProfileBuildsResponse(String username, long total, List<ProfileBuildItem> items) {
}

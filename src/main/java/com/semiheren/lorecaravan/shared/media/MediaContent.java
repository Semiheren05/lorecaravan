package com.semiheren.lorecaravan.shared.media;

import org.springframework.core.io.Resource;

/** File content together with the content type recorded at upload time. */
public record MediaContent(String contentType, Resource resource) {
}

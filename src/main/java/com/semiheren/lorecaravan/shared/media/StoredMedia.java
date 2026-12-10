package com.semiheren.lorecaravan.shared.media;

/** Result of an upload. {@code url} is the public path ({@code /media/{key}}). */
public record StoredMedia(long id, String key, String url, String contentType, long sizeBytes, Integer width,
        Integer height) {
}

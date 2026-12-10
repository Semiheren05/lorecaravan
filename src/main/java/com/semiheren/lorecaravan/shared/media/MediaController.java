package com.semiheren.lorecaravan.shared.media;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Public, immutable serving of uploaded media by storage key. */
@RestController
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @GetMapping("/media/{key:.+}")
    public ResponseEntity<Resource> get(@PathVariable String key) {
        MediaContent content = mediaService.find(key).orElseThrow(() -> new NotFoundException("Media not found"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable")
                .header("X-Content-Type-Options", "nosniff")
                .body(content.resource());
    }
}

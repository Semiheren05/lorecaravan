package com.semiheren.lorecaravan.shared.media;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** Validates, stores and serves uploaded images. */
@Service
public class MediaService {

    /** Maximum accepted upload size (also capped by {@code spring.servlet.multipart.max-file-size}). */
    public static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final int MAX_DIMENSION = 8000;

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final MediaStorage storage;
    private final MediaRepository repository;

    public MediaService(MediaStorage storage, MediaRepository repository) {
        this.storage = storage;
        this.repository = repository;
        ImageIO.setUseCache(false);
    }

    /** Stores a PNG/JPEG/WebP image. The type is detected from the file content, not from headers or file name. */
    @Transactional
    public StoredMedia upload(MultipartFile file, Long uploaderId) {
        if (file == null || file.isEmpty()) {
            throw new InvalidMediaException("media.error.empty");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new InvalidMediaException("media.error.toolarge");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ImageType type = ImageType.detect(bytes).orElseThrow(() -> new InvalidMediaException("media.error.type"));
        int[] size = readDimensions(bytes, type);
        Integer width = size == null ? null : size[0];
        Integer height = size == null ? null : size[1];

        String key = UUID.randomUUID() + "." + type.extension();
        storage.store(key, bytes);
        deleteFileIfNotCommitted(key);
        try {
            Media saved = repository.save(new Media(key, type.contentType(), bytes.length, width, height, uploaderId));
            log.info("Media stored: id={} type={} bytes={}", saved.getId(), type.contentType(), bytes.length);
            return new StoredMedia(saved.getId(), key, MediaKeys.urlFor(key), type.contentType(), bytes.length,
                    width, height);
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public Optional<MediaContent> find(String key) {
        if (!MediaKeys.isValid(key)) {
            return Optional.empty();
        }
        return repository.findByStorageKey(key)
                .flatMap(media -> storage.load(key).map(resource -> new MediaContent(media.getContentType(), resource)));
    }

    /** Storage keys for the given media ids in one query (ids without media are absent from the result). */
    @Transactional(readOnly = true)
    public Map<Long, String> keysByIds(Collection<Long> ids) {
        Map<Long, String> keys = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return keys;
        }
        repository.findAllByIdIn(ids).forEach(media -> keys.put(media.getId(), media.getStorageKey()));
        return keys;
    }

    /** Removes the database row and the file. Callers must first clear references (the FK also sets them to null). */
    @Transactional
    public void delete(Long mediaId) {
        if (mediaId == null) {
            return;
        }
        repository.findById(mediaId).ifPresent(media -> {
            repository.delete(media);
            deleteFileAfterCommit(media.getStorageKey());
        });
    }

    /** The file goes away only once the row deletion is committed; without a transaction it goes right away. */
    private void deleteFileAfterCommit(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storage.delete(key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
    }

    /** A freshly stored file is removed again when the surrounding transaction does not commit (no orphans). */
    private void deleteFileIfNotCommitted(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.delete(key);
                    log.info("Uploaded file removed after rollback: key={}", key);
                }
            }
        });
    }

    /** Reads only the header (no pixel decoding). Returns null when the size is unknown (WebP without a reader). */
    private int[] readDimensions(byte[] bytes, ImageType type) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                if (type == ImageType.WEBP) {
                    return null;
                }
                throw new InvalidMediaException("media.error.unreadable");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                    throw new InvalidMediaException("media.error.dimensions");
                }
                return new int[] {width, height};
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof InvalidMediaException invalid) {
                throw invalid;
            }
            if (type == ImageType.WEBP) {
                return null;
            }
            throw new InvalidMediaException("media.error.unreadable");
        }
    }
}

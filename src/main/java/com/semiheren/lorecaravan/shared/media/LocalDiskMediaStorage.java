package com.semiheren.lorecaravan.shared.media;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Stores media as plain files below {@code lorecaravan.media.dir}. Keys must match {@link MediaKeys#PATTERN}. */
@Component
public class LocalDiskMediaStorage implements MediaStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalDiskMediaStorage.class);

    private final Path root;

    public LocalDiskMediaStorage(MediaProperties properties) {
        this.root = Path.of(properties.dir()).toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, byte[] content) {
        Path target = resolve(key);
        try {
            Files.createDirectories(root);
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store media " + key, e);
        }
    }

    @Override
    public Optional<Resource> load(String key) {
        if (!MediaKeys.isValid(key)) {
            return Optional.empty();
        }
        Path path = resolve(key);
        return Files.isRegularFile(path) ? Optional.of(new FileSystemResource(path)) : Optional.empty();
    }

    @Override
    public void delete(String key) {
        if (!MediaKeys.isValid(key)) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            log.warn("Could not delete media file {}", key, e);
        }
    }

    private Path resolve(String key) {
        if (!MediaKeys.isValid(key)) {
            throw new IllegalArgumentException("Invalid media key");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid media key");
        }
        return path;
    }
}

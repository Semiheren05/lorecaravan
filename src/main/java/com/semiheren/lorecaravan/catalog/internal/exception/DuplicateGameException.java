package com.semiheren.lorecaravan.catalog.internal.exception;

/** A published game with the requested name already exists; the user should visit it instead. */
public class DuplicateGameException extends RuntimeException {

    private final String slug;
    private final String name;

    public DuplicateGameException(String slug, String name) {
        super("Game already exists: " + slug);
        this.slug = slug;
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public String getName() {
        return name;
    }
}

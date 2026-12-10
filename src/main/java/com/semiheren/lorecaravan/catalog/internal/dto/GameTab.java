package com.semiheren.lorecaravan.catalog.internal.dto;

/** Tabs of the game page. {@code key} is used in templates and as the URL suffix. */
public enum GameTab {
    OVERVIEW("overview", ""),
    BUILDS("builds", "/builds"),
    WIKI("wiki", "/wiki"),
    DISCUSSION("discussion", "/discussion"),
    SIMILAR("similar", "/similar");

    private final String key;
    private final String path;

    GameTab(String key, String path) {
        this.key = key;
        this.path = path;
    }

    public String key() {
        return key;
    }

    public String path() {
        return path;
    }
}

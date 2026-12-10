package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

/**
 * Admin form for creating and editing a game. A blank slug is generated from the name (create) or kept (edit).
 * Mutable (not a record) so that type mismatches surface as field errors instead of a failed construction.
 */
public class GameForm {

    @NotBlank(message = "{validation.required}")
    @Size(min = 2, max = 200, message = "{validation.game.name.size}")
    private String name;

    @Size(max = 120, message = "{validation.slug.invalid}")
    @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$|^$", message = "{validation.slug.invalid}")
    private String slug;

    @Size(max = 500, message = "{validation.summary.size}")
    private String summary;

    @Size(max = 20000, message = "{validation.description.size}")
    private String description;

    @NotBlank(message = "{validation.required}")
    @Size(max = 200, message = "{validation.developer.size}")
    private String developerName;

    @Size(max = 200, message = "{validation.publisher.size}")
    private String publisherName;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate releaseDate;

    private Boolean mmorpg;

    private List<Short> genreIds = new ArrayList<>();

    private List<Short> platformIds = new ArrayList<>();

    @Size(max = 500, message = "{validation.tags.size}")
    private String tags;

    public GameForm() {
    }

    public GameForm(String name, String slug, String summary, String description, String developerName,
            String publisherName, LocalDate releaseDate, Boolean mmorpg, List<Short> genreIds,
            List<Short> platformIds, String tags) {
        this.name = name;
        this.slug = slug;
        this.summary = summary;
        this.description = description;
        this.developerName = developerName;
        this.publisherName = publisherName;
        this.releaseDate = releaseDate;
        this.mmorpg = mmorpg;
        this.genreIds = genreIds;
        this.platformIds = platformIds;
        this.tags = tags;
    }

    public static GameForm empty() {
        return new GameForm("", "", "", "", "", "", null, false, new ArrayList<>(), new ArrayList<>(), "");
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getDeveloperName() { return developerName; }
    public void setDeveloperName(String developerName) { this.developerName = developerName; }
    public String getPublisherName() { return publisherName; }
    public void setPublisherName(String publisherName) { this.publisherName = publisherName; }
    public LocalDate getReleaseDate() { return releaseDate; }
    public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }
    public Boolean getMmorpg() { return mmorpg; }
    public void setMmorpg(Boolean mmorpg) { this.mmorpg = mmorpg; }
    public List<Short> getGenreIds() { return genreIds; }
    public void setGenreIds(List<Short> genreIds) { this.genreIds = genreIds; }
    public List<Short> getPlatformIds() { return platformIds; }
    public void setPlatformIds(List<Short> platformIds) { this.platformIds = platformIds; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
}

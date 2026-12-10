package com.semiheren.lorecaravan.catalog.internal.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

/** Admin form for adding a patch. Mutable so that a malformed date becomes a field error. */
public class PatchForm {

    @NotBlank(message = "{validation.required}")
    @Size(max = 40, message = "{validation.version.size}")
    private String version;

    @Size(max = 200, message = "{validation.patchtitle.size}")
    private String title;

    @NotNull(message = "{validation.required}")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate releasedAt;

    public PatchForm() {
    }

    public PatchForm(String version, String title, LocalDate releasedAt) {
        this.version = version;
        this.title = title;
        this.releasedAt = releasedAt;
    }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public LocalDate getReleasedAt() { return releasedAt; }
    public void setReleasedAt(LocalDate releasedAt) { this.releasedAt = releasedAt; }
}

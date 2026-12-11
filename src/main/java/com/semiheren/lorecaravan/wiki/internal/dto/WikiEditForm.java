package com.semiheren.lorecaravan.wiki.internal.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Form of a new page or an edit. Mutable so that type errors become field errors instead of a 500. */
public class WikiEditForm {

    public static final int CONTENT_MAX = 100_000;
    public static final int TITLE_MAX = 160;
    public static final int SUMMARY_MAX = 200;

    @NotBlank(message = "{validation.required}")
    @Size(max = TITLE_MAX, message = "{validation.wiki.title.size}")
    private String title;

    @NotBlank(message = "{validation.required}")
    @Size(max = CONTENT_MAX, message = "{validation.wiki.content.size}")
    private String contentMd;

    @Size(max = SUMMARY_MAX, message = "{validation.wiki.summary.size}")
    private String summary;

    /** The revision the edit started from (hidden field). */
    private Long baseRevisionId;

    @AssertTrue(message = "{validation.wiki.license.required}")
    private boolean licenseAccepted;

    public WikiEditForm() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContentMd() {
        return contentMd;
    }

    public void setContentMd(String contentMd) {
        this.contentMd = contentMd;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public Long getBaseRevisionId() {
        return baseRevisionId;
    }

    public void setBaseRevisionId(Long baseRevisionId) {
        this.baseRevisionId = baseRevisionId;
    }

    public boolean isLicenseAccepted() {
        return licenseAccepted;
    }

    public void setLicenseAccepted(boolean licenseAccepted) {
        this.licenseAccepted = licenseAccepted;
    }
}

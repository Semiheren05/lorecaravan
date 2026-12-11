package com.semiheren.lorecaravan.wiki.internal.entity;

import java.util.Optional;

/** Why a revision was rejected. COPIED_CONTENT enforces the source and copyright rule (WIK-05). */
public enum RejectReason {
    COPIED_CONTENT, LOW_QUALITY, VANDALISM, OTHER;

    public static Optional<RejectReason> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(raw.trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

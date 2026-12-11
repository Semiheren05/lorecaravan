package com.semiheren.lorecaravan.build.internal.entity;

import java.util.Optional;

/** What a build is made for (a build has exactly one). */
public enum Playstyle {
    PVE, PVP, RAID;

    /** Case-insensitive parse; empty for blank or unknown values. */
    public static Optional<Playstyle> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (Playstyle style : values()) {
            if (style.name().equalsIgnoreCase(value.trim())) {
                return Optional.of(style);
            }
        }
        return Optional.empty();
    }
}

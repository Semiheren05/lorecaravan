package com.semiheren.lorecaravan.build.internal.entity;

/** One skill line stored in the build JSON ({@code level} may be null). */
public record SkillEntry(String name, Integer level, String notes) {
}

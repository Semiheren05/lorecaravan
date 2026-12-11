package com.semiheren.lorecaravan.build.internal.entity;

import java.util.List;

/** The structured part of a build, stored as one JSON document. Lists are never null. */
public record BuildContent(List<EquipmentItem> equipment, List<SkillEntry> skills, List<StatEntry> stats) {

    public BuildContent {
        equipment = equipment == null ? List.of() : List.copyOf(equipment);
        skills = skills == null ? List.of() : List.copyOf(skills);
        stats = stats == null ? List.of() : List.copyOf(stats);
    }

    public static BuildContent empty() {
        return new BuildContent(List.of(), List.of(), List.of());
    }
}

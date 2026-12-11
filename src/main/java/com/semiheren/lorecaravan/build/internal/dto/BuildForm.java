package com.semiheren.lorecaravan.build.internal.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.util.MultiValueMap;

/**
 * Form of a build. Mutable so that type errors become field errors. The repeated rows (equipment, skills, stats)
 * have no setters: they are read with {@link #readRows(MultiValueMap)}.
 */
public class BuildForm {

    public static final int MIN_ROWS = 3;

    @NotBlank(message = "{validation.required}")
    @Size(min = 3, max = 120, message = "{validation.build.title.size}")
    private String title;

    @NotNull(message = "{validation.required}")
    private Long classId;

    @NotNull(message = "{validation.required}")
    private Long patchId;

    @NotBlank(message = "{validation.required}")
    @Pattern(regexp = "PVE|PVP|RAID", message = "{validation.build.playstyle.invalid}")
    private String playstyle;

    @Size(max = 300, message = "{validation.build.summary.size}")
    private String summary;

    @Size(max = 20000, message = "{validation.build.description.size}")
    private String descriptionMd;

    private List<String> equipSlot = new ArrayList<>();
    private List<String> equipItem = new ArrayList<>();
    private List<String> equipNotes = new ArrayList<>();
    private List<String> skillName = new ArrayList<>();
    private List<String> skillLevel = new ArrayList<>();
    private List<String> skillNotes = new ArrayList<>();
    private List<String> statName = new ArrayList<>();
    private List<String> statValue = new ArrayList<>();

    public BuildForm() {
    }

    /** Reads the parallel row parameters from the raw request parameters. */
    public void readRows(MultiValueMap<String, String> params) {
        equipSlot = RowParams.values(params, "equipSlot");
        equipItem = RowParams.values(params, "equipItem");
        equipNotes = RowParams.values(params, "equipNotes");
        skillName = RowParams.values(params, "skillName");
        skillLevel = RowParams.values(params, "skillLevel");
        skillNotes = RowParams.values(params, "skillNotes");
        statName = RowParams.values(params, "statName");
        statValue = RowParams.values(params, "statValue");
    }

    public void setRows(List<String> equipSlot, List<String> equipItem, List<String> equipNotes,
            List<String> skillName, List<String> skillLevel, List<String> skillNotes, List<String> statName,
            List<String> statValue) {
        this.equipSlot = equipSlot;
        this.equipItem = equipItem;
        this.equipNotes = equipNotes;
        this.skillName = skillName;
        this.skillLevel = skillLevel;
        this.skillNotes = skillNotes;
        this.statName = statName;
        this.statValue = statValue;
    }

    /** Cell of a row list; empty when the row does not exist (templates use it to pad rows). */
    public String cell(List<String> list, int i) {
        return RowParams.cell(list, i);
    }

    public int equipmentRowCount() {
        return Math.max(MIN_ROWS, RowParams.max(equipSlot.size(), equipItem.size(), equipNotes.size()));
    }

    public int skillRowCount() {
        return Math.max(MIN_ROWS, RowParams.max(skillName.size(), skillLevel.size(), skillNotes.size()));
    }

    public int statRowCount() {
        return Math.max(MIN_ROWS, RowParams.max(statName.size(), statValue.size()));
    }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public Long getPatchId() { return patchId; }
    public void setPatchId(Long patchId) { this.patchId = patchId; }
    public String getPlaystyle() { return playstyle; }
    public void setPlaystyle(String playstyle) { this.playstyle = playstyle; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getDescriptionMd() { return descriptionMd; }
    public void setDescriptionMd(String descriptionMd) { this.descriptionMd = descriptionMd; }
    public List<String> getEquipSlot() { return equipSlot; }
    public List<String> getEquipItem() { return equipItem; }
    public List<String> getEquipNotes() { return equipNotes; }
    public List<String> getSkillName() { return skillName; }
    public List<String> getSkillLevel() { return skillLevel; }
    public List<String> getSkillNotes() { return skillNotes; }
    public List<String> getStatName() { return statName; }
    public List<String> getStatValue() { return statValue; }
}

package com.semiheren.lorecaravan.build.internal.mapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.build.internal.dto.BuildForm;
import com.semiheren.lorecaravan.build.internal.dto.EquipmentLine;
import com.semiheren.lorecaravan.build.internal.dto.IngredientLine;
import com.semiheren.lorecaravan.build.internal.dto.RecipeForm;
import com.semiheren.lorecaravan.build.internal.dto.SkillLine;
import com.semiheren.lorecaravan.build.internal.dto.StatLine;
import com.semiheren.lorecaravan.build.internal.entity.Build;
import com.semiheren.lorecaravan.build.internal.entity.BuildContent;
import com.semiheren.lorecaravan.build.internal.entity.EquipmentItem;
import com.semiheren.lorecaravan.build.internal.entity.Ingredient;
import com.semiheren.lorecaravan.build.internal.entity.Recipe;
import com.semiheren.lorecaravan.build.internal.entity.SkillEntry;
import com.semiheren.lorecaravan.build.internal.entity.StatEntry;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;

/**
 * Converts between the row-based forms, the stored JSON values and the response lines. Rows that are completely
 * blank are dropped; every other row is validated. Error keys are form property names.
 */
@Component
public class ContentMapper {

    public static final int MAX_EQUIPMENT = 20;
    public static final int MAX_SKILLS = 40;
    public static final int MAX_STATS = 20;
    public static final int MAX_INGREDIENTS = 30;
    public static final int MAX_QUANTITY = 100_000;

    /** Validated JSON content of a build form; throws {@link ContentValidationException}. */
    public BuildContent toContent(BuildForm form) {
        Map<String, String> errors = new LinkedHashMap<>();

        List<EquipmentItem> equipment = new ArrayList<>();
        int rows = Math.max(form.getEquipSlot().size(), Math.max(form.getEquipItem().size(), form.getEquipNotes().size()));
        for (int i = 0; i < rows; i++) {
            String slot = clean(form.cell(form.getEquipSlot(), i));
            String item = clean(form.cell(form.getEquipItem(), i));
            String notes = clean(form.cell(form.getEquipNotes(), i));
            if (slot.isEmpty() && item.isEmpty() && notes.isEmpty()) {
                continue;
            }
            if (item.isEmpty() || slot.length() > 40 || item.length() > 80 || notes.length() > 200) {
                errors.put("equipSlot", "validation.build.equipment.row");
            } else {
                equipment.add(new EquipmentItem(slot, item, notes));
            }
        }
        if (equipment.size() > MAX_EQUIPMENT) {
            errors.put("equipSlot", "validation.build.equipment.max");
        }

        List<SkillEntry> skills = new ArrayList<>();
        rows = Math.max(form.getSkillName().size(), Math.max(form.getSkillLevel().size(), form.getSkillNotes().size()));
        for (int i = 0; i < rows; i++) {
            String name = clean(form.cell(form.getSkillName(), i));
            String level = clean(form.cell(form.getSkillLevel(), i));
            String notes = clean(form.cell(form.getSkillNotes(), i));
            if (name.isEmpty() && level.isEmpty() && notes.isEmpty()) {
                continue;
            }
            Integer parsedLevel = level.isEmpty() ? null : parseInt(level, 0, 999);
            if (name.isEmpty() || name.length() > 60 || notes.length() > 200 || (!level.isEmpty() && parsedLevel == null)) {
                errors.put("skillName", "validation.build.skills.row");
            } else {
                skills.add(new SkillEntry(name, parsedLevel, notes));
            }
        }
        if (skills.size() > MAX_SKILLS) {
            errors.put("skillName", "validation.build.skills.max");
        }

        List<StatEntry> stats = new ArrayList<>();
        rows = Math.max(form.getStatName().size(), form.getStatValue().size());
        for (int i = 0; i < rows; i++) {
            String name = clean(form.cell(form.getStatName(), i));
            String value = clean(form.cell(form.getStatValue(), i));
            if (name.isEmpty() && value.isEmpty()) {
                continue;
            }
            if (name.isEmpty() || value.isEmpty() || name.length() > 40 || value.length() > 20) {
                errors.put("statName", "validation.build.stats.row");
            } else {
                stats.add(new StatEntry(name, value));
            }
        }
        if (stats.size() > MAX_STATS) {
            errors.put("statName", "validation.build.stats.max");
        }

        if (!errors.isEmpty()) {
            throw new ContentValidationException(errors);
        }
        return new BuildContent(equipment, skills, stats);
    }

    /** Validated ingredients of a recipe form (1 to 30 rows); throws {@link ContentValidationException}. */
    public List<Ingredient> toIngredients(RecipeForm form) {
        Map<String, String> errors = new LinkedHashMap<>();
        List<Ingredient> ingredients = new ArrayList<>();
        int rows = Math.max(form.getIngName().size(), form.getIngQty().size());
        for (int i = 0; i < rows; i++) {
            String name = clean(form.cell(form.getIngName(), i));
            String qty = clean(form.cell(form.getIngQty(), i));
            if (name.isEmpty() && qty.isEmpty()) {
                continue;
            }
            Integer quantity = qty.isEmpty() ? null : parseInt(qty, 1, MAX_QUANTITY);
            if (name.isEmpty() || name.length() > 80 || quantity == null) {
                errors.put("ingName", "validation.recipe.ingredients.row");
            } else {
                ingredients.add(new Ingredient(name, quantity));
            }
        }
        if (!errors.containsKey("ingName") && (ingredients.isEmpty() || ingredients.size() > MAX_INGREDIENTS)) {
            errors.put("ingName", "validation.recipe.ingredients.count");
        }
        if (!errors.isEmpty()) {
            throw new ContentValidationException(errors);
        }
        return ingredients;
    }

    public BuildForm toForm(Build build) {
        BuildForm form = new BuildForm();
        form.setTitle(build.getTitle());
        form.setClassId(build.getClassId());
        form.setPatchId(build.getPatchId());
        form.setPlaystyle(build.getPlaystyle().name());
        form.setSummary(build.getSummary());
        form.setDescriptionMd(build.getDescriptionMd());
        BuildContent content = build.getContent();
        form.setRows(
                content.equipment().stream().map(EquipmentItem::slot).toList(),
                content.equipment().stream().map(EquipmentItem::item).toList(),
                content.equipment().stream().map(EquipmentItem::notes).toList(),
                content.skills().stream().map(SkillEntry::name).toList(),
                content.skills().stream().map(s -> s.level() == null ? "" : String.valueOf(s.level())).toList(),
                content.skills().stream().map(SkillEntry::notes).toList(),
                content.stats().stream().map(StatEntry::name).toList(),
                content.stats().stream().map(StatEntry::value).toList());
        return form;
    }

    public RecipeForm toForm(Recipe recipe) {
        RecipeForm form = new RecipeForm();
        form.setItemName(recipe.getItemName());
        form.setProfession(recipe.getProfession());
        form.setRequiredLevel(recipe.getRequiredLevel());
        form.setPatchId(recipe.getPatchId());
        form.setStepsMd(recipe.getStepsMd());
        form.setRows(recipe.getIngredients().stream().map(Ingredient::name).toList(),
                recipe.getIngredients().stream().map(i -> String.valueOf(i.quantity())).toList());
        return form;
    }

    public List<EquipmentLine> equipmentLines(BuildContent content) {
        return content.equipment().stream().map(e -> new EquipmentLine(e.slot(), e.item(), e.notes())).toList();
    }

    public List<SkillLine> skillLines(BuildContent content) {
        return content.skills().stream().map(s -> new SkillLine(s.name(), s.level(), s.notes())).toList();
    }

    public List<StatLine> statLines(BuildContent content) {
        return content.stats().stream().map(s -> new StatLine(s.name(), s.value())).toList();
    }

    public List<IngredientLine> ingredientLines(List<Ingredient> ingredients) {
        return ingredients.stream().map(i -> new IngredientLine(i.name(), i.quantity())).toList();
    }

    /** Trimmed text, never null. */
    public static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    /** Trimmed text or null when blank. */
    public static String blankToNull(String value) {
        String text = clean(value);
        return text.isEmpty() ? null : text;
    }

    private static Integer parseInt(String text, int min, int max) {
        if (!text.matches("\\d{1,7}")) {
            return null;
        }
        int value = Integer.parseInt(text);
        return value >= min && value <= max ? value : null;
    }
}

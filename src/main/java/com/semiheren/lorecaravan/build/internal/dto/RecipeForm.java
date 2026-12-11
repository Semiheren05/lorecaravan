package com.semiheren.lorecaravan.build.internal.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.util.MultiValueMap;

/** Form of a recipe. Mutable; the ingredient rows are read from the raw request parameters. */
public class RecipeForm {

    public static final int MIN_ROWS = 3;

    @NotBlank(message = "{validation.required}")
    @Size(min = 2, max = 120, message = "{validation.recipe.item.size}")
    private String itemName;

    @NotBlank(message = "{validation.required}")
    @Size(max = 60, message = "{validation.recipe.profession.size}")
    private String profession;

    @Min(value = 0, message = "{validation.recipe.level.range}")
    @Max(value = 1000, message = "{validation.recipe.level.range}")
    private Integer requiredLevel;

    @NotNull(message = "{validation.required}")
    private Long patchId;

    @Size(max = 10000, message = "{validation.recipe.steps.size}")
    private String stepsMd;

    private List<String> ingName = new ArrayList<>();
    private List<String> ingQty = new ArrayList<>();

    public RecipeForm() {
    }

    public void readRows(MultiValueMap<String, String> params) {
        ingName = RowParams.values(params, "ingName");
        ingQty = RowParams.values(params, "ingQty");
    }

    public void setRows(List<String> ingName, List<String> ingQty) {
        this.ingName = ingName;
        this.ingQty = ingQty;
    }

    public String cell(List<String> list, int i) {
        return RowParams.cell(list, i);
    }

    public int ingredientRowCount() {
        return Math.max(MIN_ROWS, RowParams.max(ingName.size(), ingQty.size()));
    }

    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public String getProfession() { return profession; }
    public void setProfession(String profession) { this.profession = profession; }
    public Integer getRequiredLevel() { return requiredLevel; }
    public void setRequiredLevel(Integer requiredLevel) { this.requiredLevel = requiredLevel; }
    public Long getPatchId() { return patchId; }
    public void setPatchId(Long patchId) { this.patchId = patchId; }
    public String getStepsMd() { return stepsMd; }
    public void setStepsMd(String stepsMd) { this.stepsMd = stepsMd; }
    public List<String> getIngName() { return ingName; }
    public List<String> getIngQty() { return ingQty; }
}

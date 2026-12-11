package com.semiheren.lorecaravan.build.internal.web;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.semiheren.lorecaravan.build.internal.service.BuildQueryService;
import com.semiheren.lorecaravan.build.internal.service.MarkdownPreviewService;
import com.semiheren.lorecaravan.build.internal.service.RecipeQueryService;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** HTMX helpers of the build and recipe forms: empty rows, row removal and the Markdown preview. */
@Controller
public class FormSupportController {

    private final MarkdownPreviewService previewService;

    public FormSupportController(MarkdownPreviewService previewService) {
        this.previewService = previewService;
    }

    /** An empty equipment, skill or stat row for the "Add row" buttons (members only). */
    @GetMapping("/games/{slug}/builds/rows/{kind}")
    public String buildRow(@PathVariable String slug, @PathVariable String kind) {
        return switch (kind) {
            case "equipment" -> "build/parts :: equipmentRow(slot='', item='', notes='')";
            case "skill" -> "build/parts :: skillRow(name='', level='', notes='')";
            case "stat" -> "build/parts :: statRow(name='', value='')";
            default -> throw new NotFoundException("Unknown row type");
        };
    }

    /** An empty ingredient row. */
    @GetMapping("/games/{slug}/recipes/rows/ingredient")
    public String ingredientRow(@PathVariable String slug) {
        return "build/parts :: ingredientRow(name='', qty='')";
    }

    /** Answers the "Remove" buttons of the form rows: an empty body replaces (removes) the row. */
    @GetMapping("/hx/blank")
    public ResponseEntity<String> blank() {
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body("");
    }

    /** Rendered Markdown preview of a form field. */
    @PostMapping("/markdown/preview")
    public String preview(@RequestParam(name = "descriptionMd", required = false) String descriptionMd,
            @RequestParam(name = "stepsMd", required = false) String stepsMd, Model model) {
        boolean steps = descriptionMd == null;
        int max = steps ? RecipeQueryService.STEPS_MAX : BuildQueryService.DESCRIPTION_MAX;
        model.addAttribute("previewHtml", previewService.render(steps ? stepsMd : descriptionMd, max));
        return "build/parts :: preview";
    }
}

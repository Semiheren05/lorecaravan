package com.semiheren.lorecaravan.build.internal.dto;

import java.util.List;

/** Header and select options of a create/edit form. {@code classes} is empty for recipes. */
public record FormOptions(GameHeader game, List<IdOption> classes, List<IdOption> patches, Long defaultPatchId) {
}

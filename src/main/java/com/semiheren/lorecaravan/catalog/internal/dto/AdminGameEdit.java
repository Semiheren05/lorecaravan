package com.semiheren.lorecaravan.catalog.internal.dto;

import java.util.List;

/** Everything the admin edit page needs besides the form: the game header plus selectable options. */
public record AdminGameEdit(AdminGameResponse game, GameForm form, List<OptionResponse> genres,
        List<OptionResponse> platforms) {
}

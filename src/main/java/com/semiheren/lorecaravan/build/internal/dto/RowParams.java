package com.semiheren.lorecaravan.build.internal.dto;

import java.util.ArrayList;
import java.util.List;

import org.springframework.util.MultiValueMap;

/**
 * Repeated form rows are posted as parallel parameters ({@code equipSlot}, {@code equipItem}, ...). They are read
 * from the raw request parameters because data binding would split a single value at commas.
 */
final class RowParams {

    private RowParams() {
    }

    static List<String> values(MultiValueMap<String, String> params, String name) {
        List<String> raw = params.get(name);
        List<String> values = new ArrayList<>();
        if (raw != null) {
            for (String value : raw) {
                values.add(value == null ? "" : value);
            }
        }
        return values;
    }

    /** Value of row {@code i}, or an empty string when the list is shorter. */
    static String cell(List<String> list, int i) {
        return i >= 0 && i < list.size() ? list.get(i) : "";
    }

    static int max(int... sizes) {
        int max = 0;
        for (int size : sizes) {
            max = Math.max(max, size);
        }
        return max;
    }
}

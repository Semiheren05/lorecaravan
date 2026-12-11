package com.semiheren.lorecaravan.engagement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TargetTypeTest {

    @Test
    void yolSegmenti_buyukKucukHarfeDuyarsizCozulur() {
        assertThat(TargetType.fromPath("build")).contains(TargetType.BUILD);
        assertThat(TargetType.fromPath("BUILD")).contains(TargetType.BUILD);
        assertThat(TargetType.fromPath("Recipe")).contains(TargetType.RECIPE);
    }

    @Test
    void bilinmeyenVeNullDeger_bosDoner() {
        assertThat(TargetType.fromPath("wiki")).isEmpty();
        assertThat(TargetType.fromPath("")).isEmpty();
        assertThat(TargetType.fromPath(null)).isEmpty();
    }

    @Test
    void path_kucukHarfliSegmentiVerir() {
        assertThat(TargetType.BUILD.path()).isEqualTo("build");
        assertThat(TargetType.RECIPE.path()).isEqualTo("recipe");
    }
}

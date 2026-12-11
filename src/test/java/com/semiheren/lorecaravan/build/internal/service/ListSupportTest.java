package com.semiheren.lorecaravan.build.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class ListSupportTest {

    private record Row(Long id) {
    }

    @Test
    void siralama_bilinmeyenDegerdeTopaDuser() {
        assertThat(ListSupport.sort("new")).isEqualTo("new");
        assertThat(ListSupport.sort("trending")).isEqualTo("trending");
        assertThat(ListSupport.sort("top")).isEqualTo("top");
        assertThat(ListSupport.sort("TRENDING")).isEqualTo("top");
        assertThat(ListSupport.sort("'; drop table builds")).isEqualTo("top");
        assertThat(ListSupport.sort(null)).isEqualTo("top");
    }

    @Test
    void truthy_kabulEdilenDegerler() {
        assertThat(ListSupport.truthy("true")).isTrue();
        assertThat(ListSupport.truthy("TRUE")).isTrue();
        assertThat(ListSupport.truthy("on")).isTrue();
        assertThat(ListSupport.truthy("1")).isTrue();
        assertThat(ListSupport.truthy("yes")).isFalse();
        assertThat(ListSupport.truthy("0")).isFalse();
        assertThat(ListSupport.truthy("")).isFalse();
        assertThat(ListSupport.truthy(null)).isFalse();
    }

    @Test
    void toplamSayfa_yuvarlamaVeSinirlar() {
        assertThat(ListSupport.totalPages(0)).isZero();
        assertThat(ListSupport.totalPages(1)).isEqualTo(1);
        assertThat(ListSupport.totalPages(ListSupport.PAGE_SIZE)).isEqualTo(1);
        assertThat(ListSupport.totalPages(ListSupport.PAGE_SIZE + 1)).isEqualTo(2);
    }

    @Test
    void inOrder_idSirasiniKorurVeEksikSatirlariAtlar() {
        List<Row> rows = List.of(new Row(1L), new Row(2L), new Row(3L));

        List<Row> ordered = ListSupport.inOrder(List.of(3L, 9L, 1L), rows, Row::id);

        assertThat(ordered).extracting(Row::id).containsExactly(3L, 1L);
    }
}

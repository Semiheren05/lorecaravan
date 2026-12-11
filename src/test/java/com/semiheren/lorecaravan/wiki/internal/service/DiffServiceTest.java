package com.semiheren.lorecaravan.wiki.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.semiheren.lorecaravan.wiki.internal.dto.DiffResult;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffRow;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffRow.Type;

class DiffServiceTest {

    private final DiffService service = new DiffService();

    private static String lines(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "line " + i).collect(Collectors.joining("\n"));
    }

    private static List<Type> types(DiffResult result) {
        return result.rows().stream().map(DiffRow::type).toList();
    }

    @Test
    void ayniMetinler_ozdesTrueVeSatirYok() {
        DiffResult result = service.diff("a\nb", "a\nb");

        assertThat(result.identical()).isTrue();
        assertThat(result.tooLarge()).isFalse();
        assertThat(result.rows()).isEmpty();
    }

    @Test
    void ikiBosMetin_ozdes() {
        assertThat(service.diff("", "").identical()).isTrue();
        assertThat(service.diff(null, null).identical()).isTrue();
    }

    @Test
    void crlfIleLf_ayniSayilir() {
        assertThat(service.diff("a\r\nb", "a\nb").identical()).isTrue();
    }

    @Test
    void bostanDolua_hepsiEklemeSatiri() {
        DiffResult result = service.diff("", "a\nb");

        assertThat(types(result)).containsExactly(Type.ADD, Type.ADD);
        assertThat(result.rows().get(0).leftNo()).isNull();
        assertThat(result.rows().get(0).rightNo()).isEqualTo(1);
        assertThat(result.rows().get(1).rightText()).isEqualTo("b");
    }

    @Test
    void nullOncesi_bosSayilir() {
        assertThat(types(service.diff(null, "a"))).containsExactly(Type.ADD);
    }

    @Test
    void doludanBosa_hepsiSilmeSatiri() {
        DiffResult result = service.diff("a\nb", "");

        assertThat(types(result)).containsExactly(Type.DEL, Type.DEL);
        assertThat(result.rows().get(0).rightNo()).isNull();
        assertThat(result.rows().get(0).leftText()).isEqualTo("a");
    }

    @Test
    void degisenSatir_changeOlurDigerleriAyni() {
        DiffResult result = service.diff("a\nb\nc", "a\nX\nc");

        assertThat(types(result)).containsExactly(Type.SAME, Type.CHANGE, Type.SAME);
        DiffRow change = result.rows().get(1);
        assertThat(change.leftText()).isEqualTo("b");
        assertThat(change.rightText()).isEqualTo("X");
        assertThat(change.leftNo()).isEqualTo(2);
        assertThat(change.rightNo()).isEqualTo(2);
    }

    @Test
    void ortadaEkleme_satirNumaralariKayar() {
        DiffResult result = service.diff("a\nc", "a\nb\nc");

        assertThat(types(result)).containsExactly(Type.SAME, Type.ADD, Type.SAME);
        assertThat(result.rows().get(2).leftNo()).isEqualTo(2);
        assertThat(result.rows().get(2).rightNo()).isEqualTo(3);
    }

    @Test
    void ortadanSilme_silmeSatiriVeKayanNumara() {
        DiffResult result = service.diff("a\nb\nc", "a\nc");

        assertThat(types(result)).containsExactly(Type.SAME, Type.DEL, Type.SAME);
        assertThat(result.rows().get(2).rightNo()).isEqualTo(2);
    }

    @Test
    void daha_cokSatirEklenince_changeVeAddKarisir() {
        DiffResult result = service.diff("a\nb", "a\nX\nY");

        assertThat(types(result)).containsExactly(Type.SAME, Type.CHANGE, Type.ADD);
    }

    @Test
    void degisiklikCevresinde3SatirBaglamKalir_gerisiGapOlur() {
        String before = lines(20);
        String after = before.replace("line 10", "CHANGED");

        List<DiffRow> rows = service.diff(before, after).rows();

        assertThat(rows).hasSize(9);
        assertThat(rows.get(0).type()).isEqualTo(Type.GAP);
        assertThat(rows.get(0).skipped()).isEqualTo(6);
        assertThat(rows.get(1).leftText()).isEqualTo("line 7");
        assertThat(rows.get(4).type()).isEqualTo(Type.CHANGE);
        assertThat(rows.get(7).leftText()).isEqualTo("line 13");
        assertThat(rows.get(8).type()).isEqualTo(Type.GAP);
        assertThat(rows.get(8).skipped()).isEqualTo(7);
    }

    @Test
    void degisiklikBasta_basaGapKonmaz() {
        List<DiffRow> rows = service.diff(lines(20), lines(20).replace("line 1\n", "FIRST\n")).rows();

        assertThat(rows.get(0).type()).isEqualTo(Type.CHANGE);
        assertThat(rows.get(rows.size() - 1).type()).isEqualTo(Type.GAP);
    }

    @Test
    void yakinIkiDegisiklik_arasiBaglamlaBirlesirGapOlmaz() {
        String before = lines(20);
        String after = before.replace("line 5\n", "X5\n").replace("line 10\n", "X10\n");

        List<DiffRow> rows = service.diff(before, after).rows();

        // 5 and 10 are five lines apart: context of 3 on both sides covers the lines between them
        assertThat(rows.stream().filter(r -> r.type() == Type.GAP)).hasSize(2);
        assertThat(rows.stream().filter(r -> r.type() == Type.CHANGE)).hasSize(2);
    }

    @Test
    void uzakIkiDegisiklik_ortadaGapOlur() {
        String before = lines(30);
        String after = before.replace("line 5\n", "X5\n").replace("line 25\n", "X25\n");

        List<DiffRow> rows = service.diff(before, after).rows();

        assertThat(rows.stream().filter(r -> r.type() == Type.GAP).map(DiffRow::skipped).toList())
                .containsExactly(1, 13, 2);
    }

    private static String distinctLines(String prefix, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> prefix + i).collect(Collectors.joining("\n"));
    }

    @Test
    void ortakBasVeSonSatirlarKirpilir_degisenKisaysaBuyukMetinKarsilastirilir() {
        String before = lines(50_000);
        String after = before.replace("line 25000\n", "CHANGED\n");

        DiffResult result = service.diff(before, after);

        assertThat(result.tooLarge()).isFalse();
        assertThat(result.identical()).isFalse();
        assertThat(result.rows().stream().filter(r -> r.type() == Type.CHANGE).count()).isEqualTo(1);
    }

    @Test
    void kirpmadanSonraTamSinirdaki4000Satir_karsilastirilir() {
        DiffResult result = service.diff(distinctLines("a", 2000), distinctLines("b", 2000));

        assertThat(DiffService.MAX_LINES).isEqualTo(4000);
        assertThat(result.tooLarge()).isFalse();
        assertThat(result.identical()).isFalse();
    }

    @Test
    void kirpmadanSonraSinirinUstu_tooLargeVeSatirYok() {
        DiffResult over = service.diff(distinctLines("a", 2000), distinctLines("b", 2001));
        DiffResult left = service.diff(lines(DiffService.MAX_LINES + 1), "a");
        DiffResult right = service.diff("a", lines(DiffService.MAX_LINES + 1));

        assertThat(over.tooLarge()).isTrue();
        assertThat(over.rows()).isEmpty();
        assertThat(over.identical()).isFalse();
        assertThat(left.tooLarge()).isTrue();
        assertThat(left.rows()).isEmpty();
        assertThat(right.tooLarge()).isTrue();
    }

    @Test
    void ikiBinSatirTamamenFarkli_makulSurede_biter() {
        String before = distinctLines("old ", 2000);
        String after = distinctLines("new ", 2000);
        long start = System.nanoTime();

        DiffResult result = service.diff(before, after);

        long millis = (System.nanoTime() - start) / 1_000_000;
        assertThat(result.tooLarge()).isFalse();
        assertThat(result.rows()).hasSize(2000);
        assertThat(millis).isLessThan(2000);
    }

    @Test
    void satirMetni_hamTutulurKacisSablonda() {
        DiffResult result = service.diff("a", "<script>alert(1)</script>");

        assertThat(result.rows().get(0).rightText()).isEqualTo("<script>alert(1)</script>");
    }

    @Test
    void cssSinifi_turdenTuretilir() {
        assertThat(new DiffRow(Type.GAP, null, null, null, null, 3).cssClass()).isEqualTo("diff-gap");
        assertThat(new DiffRow(Type.ADD, null, null, 1, "x", 0).cssClass()).isEqualTo("diff-add");
    }
}

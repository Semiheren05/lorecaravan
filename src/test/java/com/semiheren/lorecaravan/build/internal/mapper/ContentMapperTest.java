package com.semiheren.lorecaravan.build.internal.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.semiheren.lorecaravan.build.internal.dto.BuildForm;
import com.semiheren.lorecaravan.build.internal.dto.RecipeForm;
import com.semiheren.lorecaravan.build.internal.entity.BuildContent;
import com.semiheren.lorecaravan.build.internal.entity.Ingredient;
import com.semiheren.lorecaravan.build.internal.exception.ContentValidationException;

class ContentMapperTest {

    private final ContentMapper mapper = new ContentMapper();

    private static List<String> repeat(String value, int n) {
        return IntStream.range(0, n).mapToObj(i -> value + i).toList();
    }

    private static List<String> same(String value, int n) {
        return new ArrayList<>(java.util.Collections.nCopies(n, value));
    }

    private BuildForm form(List<String> eSlot, List<String> eItem, List<String> eNotes, List<String> sName,
            List<String> sLevel, List<String> sNotes, List<String> stName, List<String> stValue) {
        BuildForm form = new BuildForm();
        form.setRows(eSlot, eItem, eNotes, sName, sLevel, sNotes, stName, stValue);
        return form;
    }

    private BuildForm equipmentOnly(List<String> slot, List<String> item) {
        return form(slot, item, same("", item.size()), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private BuildForm skillsOnly(List<String> name, List<String> level) {
        return form(List.of(), List.of(), List.of(), name, level, same("", name.size()), List.of(), List.of());
    }

    private BuildForm statsOnly(List<String> name, List<String> value) {
        return form(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), name, value);
    }

    private RecipeForm recipe(List<String> names, List<String> qtys) {
        RecipeForm form = new RecipeForm();
        form.setRows(names, qtys);
        return form;
    }

    // ---- equipment

    @Test
    void ekipman_gecerliSatirKaydedilirVeKirpilir() {
        BuildContent content = mapper.toContent(
                form(List.of(" Head "), List.of(" Iron Helm "), List.of(" +5 "), List.of(), List.of(), List.of(),
                        List.of(), List.of()));

        assertThat(content.equipment()).hasSize(1);
        assertThat(content.equipment().get(0).slot()).isEqualTo("Head");
        assertThat(content.equipment().get(0).item()).isEqualTo("Iron Helm");
        assertThat(content.equipment().get(0).notes()).isEqualTo("+5");
    }

    @Test
    void ekipman_bosSatirlarAtlanir() {
        BuildContent content = mapper.toContent(equipmentOnly(List.of("", " ", "Head", ""),
                List.of("", "", "Helm", "")));

        assertThat(content.equipment()).hasSize(1);
    }

    @Test
    void ekipman_yirmiSatirKabul_yirmiBirReddedilir() {
        assertThat(mapper.toContent(equipmentOnly(same("s", 20), repeat("i", 20))).equipment()).hasSize(20);

        assertThatThrownBy(() -> mapper.toContent(equipmentOnly(same("s", 21), repeat("i", 21))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("equipSlot", "validation.build.equipment.max"));
    }

    @Test
    void ekipman_esyaAdiOlmayanSatirReddedilir() {
        assertThatThrownBy(() -> mapper.toContent(equipmentOnly(List.of("Head"), List.of(""))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("equipSlot", "validation.build.equipment.row"));
    }

    @Test
    void ekipman_alanUzunluklariSinirda() {
        assertThat(mapper.toContent(equipmentOnly(List.of("s".repeat(40)), List.of("i".repeat(80)))).equipment())
                .hasSize(1);
        assertThatThrownBy(() -> mapper.toContent(equipmentOnly(List.of("s".repeat(41)), List.of("i"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(equipmentOnly(List.of("s"), List.of("i".repeat(81)))))
                .isInstanceOf(ContentValidationException.class);
    }

    @Test
    void ekipman_sutunUzunluklariFarkliysaEksikHucreBosSayilir() {
        BuildContent content = mapper.toContent(
                form(List.of("Head", "Chest"), List.of("Helm", "Plate"), List.of(), List.of(), List.of(), List.of(),
                        List.of(), List.of()));

        assertThat(content.equipment()).hasSize(2);
        assertThat(content.equipment().get(1).notes()).isEmpty();
    }

    // ---- skills

    @Test
    void yetenek_seviyeSiniri_0ile999Arasi() {
        assertThat(mapper.toContent(skillsOnly(List.of("a", "b"), List.of("0", "999"))).skills()).hasSize(2);

        assertThatThrownBy(() -> mapper.toContent(skillsOnly(List.of("a"), List.of("1000"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(skillsOnly(List.of("a"), List.of("-1"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(skillsOnly(List.of("a"), List.of("abc"))))
                .isInstanceOf(ContentValidationException.class);
    }

    @Test
    void yetenek_seviyeBosOlabilir_nullKaydedilir() {
        BuildContent content = mapper.toContent(skillsOnly(List.of("a"), List.of("")));

        assertThat(content.skills()).hasSize(1);
        assertThat(content.skills().get(0).level()).isNull();
    }

    @Test
    void yetenek_kirkSatirKabul_kirkBirReddedilir() {
        assertThat(mapper.toContent(skillsOnly(repeat("n", 40), same("", 40))).skills()).hasSize(40);

        assertThatThrownBy(() -> mapper.toContent(skillsOnly(repeat("n", 41), same("", 41))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("skillName", "validation.build.skills.max"));
    }

    @Test
    void yetenek_adiOlmayanVeUzunAdliSatirReddedilir() {
        assertThatThrownBy(() -> mapper.toContent(skillsOnly(List.of(""), List.of("5"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(skillsOnly(List.of("n".repeat(61)), List.of(""))))
                .isInstanceOf(ContentValidationException.class);
        assertThat(mapper.toContent(skillsOnly(List.of("n".repeat(60)), List.of(""))).skills()).hasSize(1);
    }

    @Test
    void yetenek_bosSatirlarAtlanir() {
        BuildContent content = mapper.toContent(skillsOnly(List.of("", "x", ""), List.of("", "", "")));

        assertThat(content.skills()).hasSize(1);
    }

    // ---- stats

    @Test
    void stat_yirmiSatirKabul_yirmiBirReddedilir() {
        assertThat(mapper.toContent(statsOnly(repeat("s", 20), same("5", 20))).stats()).hasSize(20);

        assertThatThrownBy(() -> mapper.toContent(statsOnly(repeat("s", 21), same("5", 21))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("statName", "validation.build.stats.max"));
    }

    @Test
    void stat_adVeDegerZorunlu() {
        assertThatThrownBy(() -> mapper.toContent(statsOnly(List.of("STR"), List.of(""))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(statsOnly(List.of(""), List.of("5"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(statsOnly(List.of("n".repeat(41)), List.of("5"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toContent(statsOnly(List.of("n"), List.of("v".repeat(21)))))
                .isInstanceOf(ContentValidationException.class);
    }

    @Test
    void tumSatirlarBos_bosIcerikDoner() {
        BuildContent content = mapper.toContent(new BuildForm());

        assertThat(content.equipment()).isEmpty();
        assertThat(content.skills()).isEmpty();
        assertThat(content.stats()).isEmpty();
    }

    @Test
    void birdenCokBolumdekiHatalarTopluRaporlanir() {
        BuildForm form = form(List.of("s"), List.of(""), List.of(""), List.of(""), List.of("5"), List.of(""),
                List.of("x"), List.of(""));

        assertThatThrownBy(() -> mapper.toContent(form)).isInstanceOfSatisfying(ContentValidationException.class,
                e -> assertThat(e.getErrors()).containsKeys("equipSlot", "skillName", "statName"));
    }

    // ---- ingredients

    @Test
    void malzeme_birIleOtuzArasiKabul() {
        assertThat(mapper.toIngredients(recipe(List.of("Iron"), List.of("1")))).hasSize(1);
        assertThat(mapper.toIngredients(recipe(repeat("m", 30), same("2", 30)))).hasSize(30);
    }

    @Test
    void malzeme_sifirMalzemeReddedilir() {
        assertThatThrownBy(() -> mapper.toIngredients(recipe(List.of("", " "), List.of("", ""))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("ingName",
                                "validation.recipe.ingredients.count"));
        assertThatThrownBy(() -> mapper.toIngredients(new RecipeForm())).isInstanceOf(ContentValidationException.class);
    }

    @Test
    void malzeme_otuzBirReddedilir() {
        assertThatThrownBy(() -> mapper.toIngredients(recipe(repeat("m", 31), same("2", 31))))
                .isInstanceOfSatisfying(ContentValidationException.class,
                        e -> assertThat(e.getErrors()).containsEntry("ingName",
                                "validation.recipe.ingredients.count"));
    }

    @Test
    void malzeme_miktarSiniri_1ile100000() {
        List<Ingredient> ok = mapper.toIngredients(recipe(List.of("a", "b"), List.of("1", "100000")));
        assertThat(ok).extracting(Ingredient::quantity).containsExactly(1, 100000);

        for (String bad : List.of("0", "100001", "-3", "abc", "1.5", "", "99999999")) {
            assertThatThrownBy(() -> mapper.toIngredients(recipe(List.of("a"), List.of(bad))))
                    .as("miktar %s", bad).isInstanceOf(ContentValidationException.class);
        }
    }

    @Test
    void malzeme_adsizSatirVeUzunAdReddedilir() {
        assertThatThrownBy(() -> mapper.toIngredients(recipe(List.of(""), List.of("3"))))
                .isInstanceOf(ContentValidationException.class);
        assertThatThrownBy(() -> mapper.toIngredients(recipe(List.of("n".repeat(81)), List.of("3"))))
                .isInstanceOf(ContentValidationException.class);
        assertThat(mapper.toIngredients(recipe(List.of("n".repeat(80)), List.of("3")))).hasSize(1);
    }

    @Test
    void malzeme_bosSatirlarAtlanirDigerleriKalir() {
        List<Ingredient> result = mapper.toIngredients(recipe(List.of("", "Iron", ""), List.of("", "4", "")));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).name()).isEqualTo("Iron");
    }

    // ---- helpers

    @Test
    void cleanVeBlankToNull() {
        assertThat(ContentMapper.clean(null)).isEmpty();
        assertThat(ContentMapper.clean("  x ")).isEqualTo("x");
        assertThat(ContentMapper.blankToNull("   ")).isNull();
        assertThat(ContentMapper.blankToNull(" a ")).isEqualTo("a");
    }
}

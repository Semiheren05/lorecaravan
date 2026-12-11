package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Recipes: CRUD, filters and ingredient limits. */
class RecipeFlowTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;
    private Cookie authorCookie;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
        authorCookie = userCookie(author);
    }

    private long recipeCount() {
        return count("select count(*) from recipes where game_id = ?", game.id());
    }

    private String patch() {
        return String.valueOf(game.patchId());
    }

    @Test
    void olusturma_gecerliForm_detayAcilirMalzemelerKaydedilir() throws Exception {
        String name = "Healing Potion " + unique();
        MvcResult result = mockMvc.perform(recipeForm(game.recipesUrl() + "/new", authorCookie, name, patch()))
                .andExpect(status().is3xxRedirection()).andReturn();
        long id = idFromLocation(result);

        assertThat(count("select jsonb_array_length(ingredients) from recipes where id = ?", id)).isEqualTo(2);
        mockMvc.perform(get(recipeUrl(game, id, name)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)))
                .andExpect(content().string(containsString("Herb")))
                .andExpect(content().string(containsString("<strong>well</strong>")));
    }

    @Test
    void anonimOlusturma_loginCsrfsizOlusturma403() throws Exception {
        mockMvc.perform(recipeForm(game.recipesUrl() + "/new", null, "Anon recipe", patch()))
                .andExpect(status().is3xxRedirection()).andExpect(header().string("Location", "/login"));
        mockMvc.perform(post(game.recipesUrl() + "/new").cookie(authorCookie).param("itemName", "x"))
                .andExpect(status().isForbidden());

        assertThat(recipeCount()).isZero();
    }

    @Test
    void mmorpgOlmayanOyun_404() throws Exception {
        String name = uniqueName("Plain");
        createGame(slug(name), name, "PUBLISHED", false, null);

        mockMvc.perform(get("/games/" + slug(name) + "/recipes")).andExpect(status().isNotFound());
        mockMvc.perform(get("/games/" + slug(name) + "/recipes/new").cookie(authorCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void malzemeSinirlari() throws Exception {
        // 0 malzeme
        mockMvc.perform(post(game.recipesUrl() + "/new").with(csrf()).cookie(authorCookie)
                .param("itemName", "Zero " + unique()).param("profession", "Alchemy").param("patchId", patch())
                .param("ingName", "", "").param("ingQty", "", "")).andExpect(status().isOk());
        assertThat(recipeCount()).isZero();

        // 31 malzeme
        var many = post(game.recipesUrl() + "/new").with(csrf()).cookie(authorCookie)
                .param("itemName", "Many " + unique()).param("profession", "Alchemy").param("patchId", patch());
        for (int i = 0; i < 31; i++) {
            many.param("ingName", "I" + i).param("ingQty", "1");
        }
        mockMvc.perform(many).andExpect(status().isOk());
        assertThat(recipeCount()).isZero();

        // 30 malzeme, miktar siniri 1 ve 100000
        var thirty = post(game.recipesUrl() + "/new").with(csrf()).cookie(authorCookie)
                .param("itemName", "Thirty " + unique()).param("profession", "Alchemy").param("patchId", patch());
        for (int i = 0; i < 30; i++) {
            thirty.param("ingName", "I" + i).param("ingQty", i == 0 ? "1" : "100000");
        }
        mockMvc.perform(thirty).andExpect(status().is3xxRedirection());
        assertThat(recipeCount()).isEqualTo(1);
    }

    @Test
    void gecersizMiktarlar_kaydedilmez() throws Exception {
        for (String qty : new String[] {"0", "100001", "-1", "abc", ""}) {
            mockMvc.perform(recipeForm(game.recipesUrl() + "/new", authorCookie, "Qty " + unique(), patch())
                    .param("ingName", "Extra").param("ingQty", qty))
                    .andExpect(status().isOk());
        }
        assertThat(recipeCount()).isZero();
    }

    @Test
    void seviyeSiniri_0ile1000Arasi() throws Exception {
        for (String level : new String[] {"-1", "1001", "abc"}) {
            mockMvc.perform(post(game.recipesUrl() + "/new").with(csrf()).cookie(authorCookie).param("itemName", "Lvl " + unique()).param("profession", "Alchemy").param("patchId", patch()).param("ingName", "Ore").param("ingQty", "1")
                    .param("requiredLevel", level)).andExpect(status().isOk());
        }
        assertThat(recipeCount()).isZero();

        for (String level : new String[] {"0", "1000", ""}) {
            // requiredLevel already set to 10 by the helper; the extra value makes a list, so use a fresh request
            mockMvc.perform(post(game.recipesUrl() + "/new").with(csrf()).cookie(authorCookie)
                    .param("itemName", "Okay " + unique()).param("profession", "Smithing").param("patchId", patch())
                    .param("requiredLevel", level).param("ingName", "Ore").param("ingQty", "3"))
                    .andExpect(status().is3xxRedirection());
        }
        assertThat(recipeCount()).isEqualTo(3);
    }

    @Test
    void baskaOyununYamasi_reddedilir_tipHatasi500Vermez() throws Exception {
        Mmo other = createMmo();

        mockMvc.perform(recipeForm(game.recipesUrl() + "/new", authorCookie, "Idor " + unique(),
                String.valueOf(other.patchId())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a patch of this game.")));
        mockMvc.perform(recipeForm(game.recipesUrl() + "/new", authorCookie, "Type " + unique(), "abc"))
                .andExpect(status().isOk());

        assertThat(recipeCount()).isZero();
    }

    @Test
    void listeVeFiltreler_meslekYamaVeSiralama() throws Exception {
        long newPatch = createPatch(game.id(), "2.0", LocalDate.of(2025, 6, 1));
        String alchemy = "AlchemyRecipe" + unique();
        String smith = "SmithRecipe" + unique();
        insertRecipe(game, author.id(), alchemy, "Alchemy", game.patchId(), "PUBLISHED");
        insertRecipe(game, author.id(), smith, "Smithing", newPatch, "PUBLISHED");

        assertThat(listPage(game, "")).contains(alchemy).contains(smith);
        assertThat(listPage(game, "?profession=Alchemy")).contains(alchemy).doesNotContain(smith);
        assertThat(listPage(game, "?profession=Smithing")).contains(smith).doesNotContain(alchemy);
        assertThat(listPage(game, "?patch=1.0")).contains(alchemy).doesNotContain(smith);
        assertThat(listPage(game, "?current=true")).contains(smith).doesNotContain(alchemy);
        assertThat(listPage(game, "?profession=Nope")).contains(alchemy).contains(smith);
        for (String sort : new String[] {"top", "new", "trending", "zzz"}) {
            listPage(game, "?sort=" + sort);
        }
        listPage(game, "?page=abc&sort=%00&patch=<>&profession=%27");
    }

    private String listPage(Mmo g, String query) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get(g.recipesUrl() + query)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
    }

    @Test
    void silinenTarifListedeVeDetaydaYok_oldPatchRozeti() throws Exception {
        String gone = "GoneRecipe" + unique();
        String old = "OldRecipe" + unique();
        long goneId = insertRecipe(game, author.id(), gone, "Alchemy", game.patchId(), "DELETED");
        long oldId = insertRecipe(game, author.id(), old, "Alchemy", game.patchId(), "PUBLISHED");

        assertThat(listPage(game, "")).contains(old).doesNotContain(gone);
        mockMvc.perform(get(recipeUrl(game, goneId, gone))).andExpect(status().isNotFound());
        mockMvc.perform(get(recipeUrl(game, oldId, old))).andExpect(content().string(not(containsString("Old patch"))));

        createPatch(game.id(), "2.0", LocalDate.of(2025, 6, 1));
        mockMvc.perform(get(recipeUrl(game, oldId, old))).andExpect(content().string(containsString("Old patch")));
    }

    @Test
    void detay_yanlisSlug301_bozukYol404() throws Exception {
        String name = "Slug " + unique();
        long id = insertRecipe(game, author.id(), name, "Alchemy", game.patchId(), "PUBLISHED");

        mockMvc.perform(get(game.recipesUrl() + "/" + id + "-wrong")).andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", recipeUrl(game, id, name)));
        mockMvc.perform(get(game.recipesUrl() + "/abc")).andExpect(status().isNotFound());
        mockMvc.perform(get(game.recipesUrl() + "/-1")).andExpect(status().isNotFound());
    }

    @Test
    void duzenleme_yazar_guncellerBaskasi403() throws Exception {
        long id = insertRecipe(game, author.id(), "Before " + unique(), "Alchemy", game.patchId(), "PUBLISHED");
        jdbc.update("update recipes set ingredients = '[{\"name\":\"Old\",\"quantity\":1}]'::jsonb where id = ?", id);
        String url = game.recipesUrl() + "/" + id + "-x/edit";
        String newName = "After " + unique();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                .cookie(authorCookie)).andExpect(status().isOk()).andExpect(content().string(containsString("Old")));
        mockMvc.perform(recipeForm(url, userCookie(createActiveUser()), "Hacked", patch()))
                .andExpect(status().isForbidden());
        mockMvc.perform(recipeForm(url, authorCookie, newName, patch())).andExpect(status().is3xxRedirection());

        assertThat(jdbc.queryForObject("select item_name from recipes where id = ?", String.class, id))
                .isEqualTo(newName);
        assertThat(count("select jsonb_array_length(ingredients) from recipes where id = ?", id)).isEqualTo(2);
    }

    @Test
    void silme_yazarModeratorSilerBaskasiSilemez() throws Exception {
        long mine = insertRecipe(game, author.id(), "Mine " + unique(), "Alchemy", game.patchId(), "PUBLISHED");
        long modTarget = insertRecipe(game, author.id(), "Mod " + unique(), "Alchemy", game.patchId(), "PUBLISHED");

        mockMvc.perform(post(game.recipesUrl() + "/" + mine + "-x/delete").with(csrf())
                .cookie(userCookie(createActiveUser()))).andExpect(status().isForbidden());
        mockMvc.perform(post(game.recipesUrl() + "/" + mine + "-x/delete").with(csrf()).cookie(authorCookie))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post(game.recipesUrl() + "/" + modTarget + "-x/delete").with(csrf())
                .cookie(cookieWithRoles(createActiveUser(), "MODERATOR"))).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from recipes where id in (?, ?) and status = 'DELETED'", mine, modTarget))
                .isEqualTo(2);
    }

    @Test
    void htmxSatirParcalari_uyelereAcik_anonimLogin_bilinmeyenTur404() throws Exception {
        mockMvc.perform(get(game.buildsUrl() + "/rows/equipment").cookie(authorCookie))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"equipSlot\"")));
        mockMvc.perform(get(game.buildsUrl() + "/rows/skill").cookie(authorCookie))
                .andExpect(content().string(containsString("name=\"skillName\"")));
        mockMvc.perform(get(game.buildsUrl() + "/rows/stat").cookie(authorCookie))
                .andExpect(content().string(containsString("name=\"statName\"")));
        mockMvc.perform(get(game.recipesUrl() + "/rows/ingredient").cookie(authorCookie))
                .andExpect(status().isOk()).andExpect(content().string(containsString("name=\"ingName\"")));
        mockMvc.perform(get(game.buildsUrl() + "/rows/bogus").cookie(authorCookie)).andExpect(status().isNotFound());
        mockMvc.perform(get(game.buildsUrl() + "/rows/equipment")).andExpect(status().is3xxRedirection());
    }
}

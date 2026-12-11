package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/** Builds: create, detail, edit, delete, outdated mark and the patch badges. */
class BuildFlowTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;
    private Cookie authorCookie;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
        authorCookie = userCookie(author);
    }

    private long buildCount() {
        return count("select count(*) from builds where game_id = ?", game.id());
    }

    private long createViaForm(String title) throws Exception {
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, title))
                .andExpect(status().is3xxRedirection()).andReturn();
        return idFromLocation(result);
    }

    // ---- create

    @Test
    void anonimOlusturma_loginSayfasinaYonlendirilir() throws Exception {
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", null, game, "Anon build"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(buildCount()).isZero();
    }

    @Test
    void anonimFormSayfasi_loginSayfasinaYonlendirilir() throws Exception {
        mockMvc.perform(get(game.buildsUrl() + "/new"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("/login")));
    }

    @Test
    void csrfOlmadanOlusturma_403() throws Exception {
        mockMvc.perform(post(game.buildsUrl() + "/new").cookie(authorCookie).param("title", "No csrf"))
                .andExpect(status().isForbidden());

        assertThat(buildCount()).isZero();
    }

    @Test
    void kimlikliKullaniciFormuGorur() throws Exception {
        mockMvc.perform(get(game.buildsUrl() + "/new").cookie(authorCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Warrior")))
                .andExpect(content().string(containsString("1.0")));
    }

    @Test
    void gecerliForm_buildKaydedilirVeDetaySayfasiAcilir() throws Exception {
        String title = "Fire Mage " + unique();
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, title))
                .andExpect(status().is3xxRedirection()).andReturn();
        long id = idFromLocation(result);

        assertThat(result.getResponse().getHeader("Location")).endsWith(buildUrl(game, id, title));
        assertThat(count("select count(*) from builds where id = ? and author_id = ? and status = 'PUBLISHED'",
                id, author.id())).isEqualTo(1);
        mockMvc.perform(get(buildUrl(game, id, title)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(title)))
                .andExpect(content().string(containsString("<strong>bold</strong>")));
    }

    @Test
    void bosSatirlarKaydedilmez_doluSatirlarKalir() throws Exception {
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, "Rows " + unique())
                .param("equipSlot", "", "Head", " ", "")
                .param("equipItem", "", "Iron Helm", "", "")
                .param("equipNotes", "", "", "", "")
                .param("skillName", "", "Fireball", "")
                .param("skillLevel", "", "5", "")
                .param("skillNotes", "", "", "")
                .param("statName", "", "", "INT")
                .param("statValue", "", "", "10"))
                .andExpect(status().is3xxRedirection()).andReturn();
        long id = idFromLocation(result);

        assertThat(count("select jsonb_array_length(content->'equipment') from builds where id = ?", id)).isEqualTo(1);
        assertThat(count("select jsonb_array_length(content->'skills') from builds where id = ?", id)).isEqualTo(1);
        assertThat(count("select jsonb_array_length(content->'stats') from builds where id = ?", id)).isEqualTo(1);
    }

    @Test
    void satirdaVirgulOlanDegerlerBolunmez() throws Exception {
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, "Comma " + unique())
                .param("equipSlot", "Head").param("equipItem", "Helm, of the Bear").param("equipNotes", "a,b"))
                .andExpect(status().is3xxRedirection()).andReturn();

        assertThat(jdbc.queryForObject("select content->'equipment'->0->>'item' from builds where id = ?",
                String.class, idFromLocation(result))).isEqualTo("Helm, of the Bear");
    }

    @Test
    void mmorpgOlmayanOyun_404() throws Exception {
        String name = uniqueName("Plain");
        createGame(slug(name), name, "PUBLISHED", false, null);

        mockMvc.perform(get("/games/" + slug(name) + "/builds/new").cookie(authorCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/games/" + slug(name) + "/builds/new").with(csrf()).cookie(authorCookie)
                .param("title", "Whatever"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/games/" + slug(name) + "/builds")).andExpect(status().isNotFound());
    }

    @Test
    void taslakMmorpgOyunu_404() throws Exception {
        String name = uniqueName("Draft");
        createGame(slug(name), name, "DRAFT", true, null);

        mockMvc.perform(get("/games/" + slug(name) + "/builds/new").cookie(authorCookie))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/games/" + slug(name) + "/builds")).andExpect(status().isNotFound());
    }

    @Test
    void olmayanOyun_404() throws Exception {
        mockMvc.perform(get("/games/yok-" + unique() + "/builds/new").cookie(authorCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void baskaOyunununSinifi_reddedilirVeKaydedilmez() throws Exception {
        Mmo other = createMmo();

        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "IDOR class", String.valueOf(other.classId()),
                String.valueOf(game.patchId())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a class of this game.")));

        assertThat(buildCount()).isZero();
        assertThat(count("select count(*) from builds where game_id = ?", other.id())).isZero();
    }

    @Test
    void baskaOyunununYamasi_reddedilirVeKaydedilmez() throws Exception {
        Mmo other = createMmo();

        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "IDOR patch", String.valueOf(game.classId()),
                String.valueOf(other.patchId())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Choose a patch of this game.")));

        assertThat(buildCount()).isZero();
    }

    @Test
    void tipHatasi_patchIdAbc_500VermezFormuHataylaGosterir() throws Exception {
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "Type error", String.valueOf(game.classId()),
                "abc"))
                .andExpect(status().isOk());
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "Type error", "xyz",
                String.valueOf(game.patchId())))
                .andExpect(status().isOk());
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "Type error", "99999999999999999999",
                "-"))
                .andExpect(status().isOk());

        assertThat(buildCount()).isZero();
    }

    @Test
    void gecersizAlanlar_formHatayiGosterirKaydetmez() throws Exception {
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, "ab", String.valueOf(game.classId()),
                String.valueOf(game.patchId())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Title must be 3 to 120 characters long.")));
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, "Bad style " + unique())
                .param("playstyle", "XXX"))
                .andExpect(status().isOk());

        assertThat(buildCount()).isZero();
    }

    @Test
    void ekipmanSiniriAsilirsa_kaydedilmez() throws Exception {
        var request = buildForm(game.buildsUrl() + "/new", authorCookie, game, "Too many " + unique());
        for (int i = 0; i < 21; i++) {
            request.param("equipSlot", "S" + i).param("equipItem", "Item" + i).param("equipNotes", "");
        }

        mockMvc.perform(request).andExpect(status().isOk())
                .andExpect(content().string(containsString("At most 20 equipment rows are allowed.")));

        assertThat(buildCount()).isZero();
    }

    @Test
    void aciklamadaSeviyeMetniUzunlukSiniri_20001KarakterKaydedilmez() throws Exception {
        mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, "Long " + unique())
                .param("descriptionMd", "a".repeat(20001)))
                .andExpect(status().isOk());

        assertThat(buildCount()).isZero();
    }

    // ---- detail

    @Test
    void yanlisSlug_301IleDogruUrleYonlendirilir() throws Exception {
        String title = "Canonical " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(get(game.buildsUrl() + "/" + id + "-wrong-slug"))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", buildUrl(game, id, title)));
        mockMvc.perform(get(game.buildsUrl() + "/" + id))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", buildUrl(game, id, title)));
    }

    @Test
    void dogruSlug_200Doner() throws Exception {
        String title = "Right slug " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(get(buildUrl(game, id, title))).andExpect(status().isOk());
    }

    @Test
    void bozukYollar_404Doner_500Degil() throws Exception {
        mockMvc.perform(get(game.buildsUrl() + "/abc")).andExpect(status().isNotFound());
        mockMvc.perform(get(game.buildsUrl() + "/-1")).andExpect(status().isNotFound());
        mockMvc.perform(get(game.buildsUrl() + "/99999999999999999999-x")).andExpect(status().isNotFound());
        mockMvc.perform(get(game.buildsUrl() + "/999999-yok")).andExpect(status().isNotFound());
    }

    @Test
    void silinmisVeGizlenmisBuild_404() throws Exception {
        long deleted = insertBuild(game, author.id(), "Deleted one", game.classId(), game.patchId(), "PVE", 0,
                "DELETED", "0 seconds");
        long hidden = insertBuild(game, author.id(), "Hidden one", game.classId(), game.patchId(), "PVE", 0,
                "HIDDEN", "0 seconds");

        mockMvc.perform(get(buildUrl(game, deleted, "Deleted one"))).andExpect(status().isNotFound());
        mockMvc.perform(get(buildUrl(game, hidden, "Hidden one"))).andExpect(status().isNotFound());
    }

    @Test
    void baskaOyununSlugiylaBuildAcilmaz() throws Exception {
        Mmo other = createMmo();
        long id = insertBuild(game, author.id(), "Mine");

        mockMvc.perform(get(other.buildsUrl() + "/" + id + "-mine")).andExpect(status().isNotFound());
    }

    @Test
    void aciklamadakiScript_ciktidaCalisabilirHaldeYoktur() throws Exception {
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, "Xss " + unique())
                .param("descriptionMd", "<script>alert(1)</script> [x](javascript:alert(2)) ![i](x.png) <img src=x onerror=alert(3)>"))
                .andExpect(status().is3xxRedirection()).andReturn();

        MvcResult page = mockMvc.perform(get(result.getResponse().getHeader("Location")))
                .andExpect(status().isOk()).andReturn();
        String html = page.getResponse().getContentAsString();

        assertThat(html).doesNotContain("<script>alert(1)").doesNotContain("href=\"javascript:")
                .doesNotContain("<img src=x").doesNotContain("onerror=alert(3)>");
        assertThat(html).contains("&lt;script&gt;alert(1)");
    }

    @Test
    void baslikIcindekiHtml_kacirilir() throws Exception {
        String title = "<b>Bold</b> " + unique();
        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/new", authorCookie, game, title))
                .andExpect(status().is3xxRedirection()).andReturn();

        String html = mockMvc.perform(get(result.getResponse().getHeader("Location"))).andReturn().getResponse()
                .getContentAsString();

        assertThat(html).doesNotContain("<b>Bold</b>").contains("&lt;b&gt;Bold&lt;/b&gt;");
    }

    // ---- badges

    @Test
    void guncelYamadakiBuild_rozetTasimaz_yeniYamaGelinceOldPatchRozetiCikar() throws Exception {
        String title = "Badge " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(get(buildUrl(game, id, title))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Old patch"))));

        createPatch(game.id(), "2.0", LocalDate.of(2025, 6, 1));

        mockMvc.perform(get(buildUrl(game, id, title))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Old patch")));
        mockMvc.perform(get(game.buildsUrl())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Old patch")));
    }

    @Test
    void eskiYamadaOlusturulanBuild_oldPatchRozetiTasir_yeniYamadakiTasimaz() throws Exception {
        long newPatch = createPatch(game.id(), "2.0", LocalDate.of(2025, 6, 1));
        String oldTitle = "Old one " + unique();
        String newTitle = "New one " + unique();
        long oldId = insertBuild(game, author.id(), oldTitle);
        long newId = insertBuild(game, author.id(), newTitle, game.classId(), newPatch, "PVE", 0, "PUBLISHED",
                "0 seconds");

        mockMvc.perform(get(buildUrl(game, oldId, oldTitle)))
                .andExpect(content().string(containsString("Old patch")))
                .andExpect(content().string(containsString(
                        "This build was made for an older game patch and may no longer apply.")));
        mockMvc.perform(get(buildUrl(game, newId, newTitle)))
                .andExpect(content().string(not(containsString("Old patch"))));
    }

    @Test
    void outdatedIsaretliBuild_outdatedRozetiTasir() throws Exception {
        String title = "Outdated " + unique();
        long id = insertBuild(game, author.id(), title);
        jdbc.update("update builds set marked_outdated = true where id = ?", id);

        mockMvc.perform(get(buildUrl(game, id, title)))
                .andExpect(content().string(containsString("badge badge-danger")));
        mockMvc.perform(get(game.buildsUrl()))
                .andExpect(content().string(containsString("badge badge-danger")));
    }

    // ---- edit

    @Test
    void yazar_duzenlemeFormunuGorur_baskasi403_anonimLogin() throws Exception {
        String title = "Edit form " + unique();
        long id = insertBuild(game, author.id(), title);
        String url = game.buildsUrl() + "/" + id + "-" + slug(title) + "/edit";

        mockMvc.perform(get(url).cookie(authorCookie)).andExpect(status().isOk())
                .andExpect(content().string(containsString(title)));
        mockMvc.perform(get(url).cookie(userCookie(createActiveUser()))).andExpect(status().isForbidden());
        mockMvc.perform(get(url)).andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("/login")));
    }

    @Test
    void yazar_buildiGuncelleyebilir_slugBasligaGoreYenilenir() throws Exception {
        long id = insertBuild(game, author.id(), "Before " + unique());
        String newTitle = "After " + unique();

        MvcResult result = mockMvc.perform(buildForm(game.buildsUrl() + "/" + id + "-x/edit", authorCookie, game, newTitle))
                .andExpect(status().is3xxRedirection()).andReturn();

        assertThat(result.getResponse().getHeader("Location")).endsWith(buildUrl(game, id, newTitle));
        assertThat(jdbc.queryForObject("select title from builds where id = ?", String.class, id)).isEqualTo(newTitle);
        assertThat(jdbc.queryForObject("select summary from builds where id = ?", String.class, id))
                .isEqualTo("A summary");
    }

    @Test
    void baskasi_buildiGuncelleyemez() throws Exception {
        String title = "Protected " + unique();
        long id = insertBuild(game, author.id(), title);
        Cookie intruder = userCookie(createActiveUser());

        mockMvc.perform(buildForm(game.buildsUrl() + "/" + id + "-x/edit", intruder, game, "Hacked " + unique()))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select title from builds where id = ?", String.class, id)).isEqualTo(title);
    }

    @Test
    void moderatorBile_baskasininBuildiniDuzenleyemez() throws Exception {
        long id = insertBuild(game, author.id(), "Not for mods " + unique());
        Cookie mod = cookieWithRoles(createActiveUser(), "MODERATOR");

        mockMvc.perform(buildForm(game.buildsUrl() + "/" + id + "-x/edit", mod, game, "Changed by mod"))
                .andExpect(status().isForbidden());
    }

    @Test
    void guncellemedeBaskaOyunSinifiReddedilir() throws Exception {
        Mmo other = createMmo();
        String title = "Update idor " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(buildForm(game.buildsUrl() + "/" + id + "-x/edit", authorCookie, title,
                String.valueOf(other.classId()), String.valueOf(game.patchId())))
                .andExpect(status().isOk());

        assertThat(count("select class_id from builds where id = ?", id)).isEqualTo(game.classId());
    }

    // ---- delete

    @Test
    void yazar_buildiSiler_listedenVeDetaydanKaybolur() throws Exception {
        String title = "To delete " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(post(buildUrl(game, id, title) + "/delete").with(csrf()).cookie(authorCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(game.buildsUrl()));

        assertThat(jdbc.queryForObject("select status from builds where id = ?", String.class, id))
                .isEqualTo("DELETED");
        mockMvc.perform(get(game.buildsUrl())).andExpect(content().string(not(containsString(title))));
        mockMvc.perform(get(buildUrl(game, id, title))).andExpect(status().isNotFound());
        mockMvc.perform(post(buildUrl(game, id, title) + "/delete").with(csrf()).cookie(authorCookie))
                .andExpect(status().isNotFound());
    }

    @Test
    void baskasi_buildiSilemez() throws Exception {
        String title = "Keep " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(post(buildUrl(game, id, title) + "/delete").with(csrf()).cookie(userCookie(createActiveUser())))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select status from builds where id = ?", String.class, id))
                .isEqualTo("PUBLISHED");
    }

    @Test
    void moderatorVeAdmin_baskasininBuildiniSilebilir() throws Exception {
        long first = insertBuild(game, author.id(), "Mod delete " + unique());
        long second = insertBuild(game, author.id(), "Admin delete " + unique());

        mockMvc.perform(post(game.buildsUrl() + "/" + first + "-x/delete").with(csrf())
                .cookie(cookieWithRoles(createActiveUser(), "MODERATOR")))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post(game.buildsUrl() + "/" + second + "-x/delete").with(csrf())
                .cookie(cookieWithRoles(createActiveUser(), "ADMIN")))
                .andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from builds where id in (?, ?) and status = 'DELETED'", first, second))
                .isEqualTo(2);
    }

    @Test
    void silmeCsrfOlmadan_403() throws Exception {
        long id = insertBuild(game, author.id(), "Csrf delete");

        mockMvc.perform(post(game.buildsUrl() + "/" + id + "-x/delete").cookie(authorCookie))
                .andExpect(status().isForbidden());
    }

    // ---- outdated

    @Test
    void outdatedIsaretleme_siradanKullanici403() throws Exception {
        long id = insertBuild(game, author.id(), "Plain user");

        mockMvc.perform(post(game.buildsUrl() + "/" + id + "-x/outdated").with(csrf()).cookie(authorCookie))
                .andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select marked_outdated from builds where id = ?", Boolean.class, id)).isFalse();
    }

    @Test
    void outdatedIsaretleme_editorModeratorVeAdminYapabilir_geriAlinabilir() throws Exception {
        for (String role : new String[] {"EDITOR", "MODERATOR", "ADMIN"}) {
            long id = insertBuild(game, author.id(), "Outdated by " + role);
            Cookie cookie = cookieWithRoles(createActiveUser(), role);

            mockMvc.perform(post(game.buildsUrl() + "/" + id + "-x/outdated").with(csrf()).cookie(cookie))
                    .andExpect(status().is3xxRedirection());
            assertThat(jdbc.queryForObject("select marked_outdated from builds where id = ?", Boolean.class, id))
                    .as(role).isTrue();
            assertThat(count("select marked_outdated_by from builds where id = ?", id)).isNotZero();

            mockMvc.perform(post(game.buildsUrl() + "/" + id + "-x/current").with(csrf()).cookie(cookie))
                    .andExpect(status().is3xxRedirection());
            assertThat(jdbc.queryForObject("select marked_outdated from builds where id = ?", Boolean.class, id))
                    .as(role).isFalse();
        }
    }

    @Test
    void outdatedIsaretleme_anonimLoginSayfasinaGider() throws Exception {
        long id = insertBuild(game, author.id(), "Anon outdated");

        mockMvc.perform(post(game.buildsUrl() + "/" + id + "-x/outdated").with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    void editorDetaySayfasindaOutdatedDugmesiniGorur_siradanKullaniciGormez() throws Exception {
        String title = "Button " + unique();
        long id = insertBuild(game, author.id(), title);

        mockMvc.perform(get(buildUrl(game, id, title)).cookie(cookieWithRoles(createActiveUser(), "EDITOR")))
                .andExpect(content().string(containsString("Mark as outdated")));
        mockMvc.perform(get(buildUrl(game, id, title)).cookie(userCookie(createActiveUser())))
                .andExpect(content().string(not(containsString("Mark as outdated"))));
    }

    @Test
    void olusturulanBuild_birdenFazlaKezOlusturulabilir_slugAyniIdFarkli() throws Exception {
        long first = createViaForm("Same title");
        long second = createViaForm("Same title");

        assertThat(first).isNotEqualTo(second);
        assertThat(buildCount()).isEqualTo(2);
    }
}

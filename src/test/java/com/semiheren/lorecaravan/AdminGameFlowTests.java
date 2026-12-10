package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Admin game management: create/edit/publish, slugs, tags and cover upload. */
class AdminGameFlowTests extends CatalogIntegrationTestBase {

    private Cookie admin;
    private TestUser adminUser;

    @BeforeEach
    void admin() {
        adminUser = createAdmin();
        admin = adminCookie(adminUser);
    }

    private MockHttpServletRequestBuilder create(String name) {
        return post("/admin/games").with(csrf()).cookie(admin).param("name", name).param("developerName", "Some Studio");
    }

    private long gameIdBySlug(String slug) {
        return jdbc.queryForObject("select id from games where slug = ?", Long.class, slug);
    }

    private MvcResult upload(long gameId, String fileName, String contentType, byte[] bytes) throws Exception {
        return mockMvc.perform(multipart("/admin/games/" + gameId + "/cover")
                .file(new MockMultipartFile("file", fileName, contentType, bytes)).with(csrf()).cookie(admin)).andReturn();
    }

    private String coverKey(long gameId) {
        return jdbc.queryForObject("select m.storage_key from games g join media m on m.id = g.cover_media_id "
                + "where g.id = ?", String.class, gameId);
    }

    // ---- create ----

    @Test
    void oyunOlusturma_slugUretirTurPlatformEtiketleriBaglarVeTaslakOlarakKaydeder() throws Exception {
        String name = "Éire Tâle " + unique();

        MvcResult result = mockMvc.perform(create(name)
                        .param("genreIds", String.valueOf(genreId("rpg")), String.valueOf(genreId("action")))
                        .param("platformIds", String.valueOf(platformId("pc")))
                        .param("tags", "Co-op, Open World ,co-op")
                        .param("mmorpg", "true")
                        .param("releaseDate", "2024-05-06")
                        .param("summary", "A summary"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/admin/games/*/edit?saved=true"))
                .andReturn();

        String slug = "eire-tale-" + name.substring("Éire Tâle ".length());
        Map<String, Object> game = jdbc.queryForMap(
                "select id, name, slug, status, is_mmorpg, release_date, developer_name, summary from games where slug = ?",
                slug);
        long id = (Long) game.get("id");
        assertThat(game.get("status")).isEqualTo("DRAFT");
        assertThat(game.get("is_mmorpg")).isEqualTo(true);
        assertThat(game.get("release_date").toString()).isEqualTo("2024-05-06");
        assertThat(game.get("developer_name")).isEqualTo("Some Studio");
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/admin/games/" + id + "/edit?saved=true");
        assertThat(count("select count(*) from game_genres where game_id = ?", id)).isEqualTo(2);
        assertThat(count("select count(*) from game_platforms where game_id = ?", id)).isEqualTo(1);
        List<String> tags = jdbc.queryForList("select t.slug from game_tags gt join tags t on t.id = gt.tag_id "
                + "where gt.game_id = ? order by t.slug", String.class, id);
        assertThat(tags).containsExactly("co-op", "open-world");
    }

    @Test
    void yeniEtiket_olusurMevcutEtiketYenidenKullanilir() throws Exception {
        String tag = "Tag" + unique();
        mockMvc.perform(create("Game " + unique()).param("tags", tag)).andExpect(status().is3xxRedirection());
        mockMvc.perform(create("Game " + unique()).param("tags", tag.toUpperCase())).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from tags where slug = ?", tag.toLowerCase())).isEqualTo(1);
        assertThat(count("select count(*) from game_tags gt join tags t on t.id = gt.tag_id where t.slug = ?",
                tag.toLowerCase())).isEqualTo(2);
    }

    @Test
    void ayniAdlaIkinciOyun_slugaIkiEklenir() throws Exception {
        String name = "Twin Game " + unique();

        mockMvc.perform(create(name)).andExpect(status().is3xxRedirection());
        mockMvc.perform(create(name)).andExpect(status().is3xxRedirection());
        mockMvc.perform(create(name)).andExpect(status().is3xxRedirection());

        String base = slug(name);
        assertThat(jdbc.queryForList("select slug from games where name = ? order by slug", String.class, name))
                .containsExactly(base, base + "-2", base + "-3");
    }

    @Test
    void rezerveAdliOyun_slugCakismasiYasamaz() throws Exception {
        mockMvc.perform(create("New")).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from games where slug = 'new-2'")).isEqualTo(1);
    }

    @Test
    void elleCakisanSlug_formHatasiVerirVeOyunOlusmaz() throws Exception {
        String taken = "taken-" + unique();
        createGame(taken, "Existing game", "PUBLISHED");

        mockMvc.perform(create("Another game").param("slug", taken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This slug is already in use.")));

        assertThat(count("select count(*) from games where name = 'Another game'")).isZero();
    }

    @Test
    void elleRezerveSlug_formHatasiVerir() throws Exception {
        mockMvc.perform(create("Reserved slug game").param("slug", "request"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This slug is already in use.")));
    }

    @Test
    void gecersizSlugBicimi_formHatasiVerir() throws Exception {
        mockMvc.perform(create("Bad slug game").param("slug", "Not A Slug!"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Slug may contain only lower-case letters")));

        assertThat(count("select count(*) from games where name = 'Bad slug game'")).isZero();
    }

    @Test
    void zorunluAlanlarEksikse_formHatasiVerir() throws Exception {
        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin).param("name", "").param("developerName", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This field is required.")));

        assertThat(count("select count(*) from games")).isZero();
    }

    @Test
    void elleVerilenSlug_kullanilir() throws Exception {
        String slug = "my-custom-" + unique();

        mockMvc.perform(create("Custom slug game").param("slug", slug)).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from games where slug = ?", slug)).isEqualTo(1);
    }

    // ---- edit / publish ----

    @Test
    void duzenleme_alanlariGunceller_slugBosIseKorunur() throws Exception {
        String slug = "edit-" + unique();
        long id = createGame(slug, "Old name", "DRAFT");

        mockMvc.perform(post("/admin/games/" + id).with(csrf()).cookie(admin)
                        .param("name", "New name").param("developerName", "New Dev").param("slug", "")
                        .param("genreIds", String.valueOf(genreId("puzzle"))).param("tags", "fresh"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/admin/games/" + id + "/edit?saved=true"));

        Map<String, Object> row = jdbc.queryForMap("select name, slug, developer_name from games where id = ?", id);
        assertThat(row.get("name")).isEqualTo("New name");
        assertThat(row.get("slug")).isEqualTo(slug);
        assertThat(row.get("developer_name")).isEqualTo("New Dev");
        assertThat(count("select count(*) from game_genres where game_id = ?", id)).isEqualTo(1);
        mockMvc.perform(get("/admin/games/" + id + "/edit").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("New name")));
    }

    @Test
    void duzenleme_baskaOyununSlugunuAlamaz() throws Exception {
        String other = "other-" + unique();
        createGame(other, "Other", "PUBLISHED");
        long id = createGame("mine-" + unique(), "Mine", "DRAFT");

        mockMvc.perform(post("/admin/games/" + id).with(csrf()).cookie(admin)
                        .param("name", "Mine").param("developerName", "Dev").param("slug", other))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This slug is already in use.")));
    }

    @Test
    void duzenleme_kendiSlugunuTekrarGonderebilir() throws Exception {
        String slug = "same-" + unique();
        long id = createGame(slug, "Same", "DRAFT");

        mockMvc.perform(post("/admin/games/" + id).with(csrf()).cookie(admin)
                        .param("name", "Same").param("developerName", "Dev").param("slug", slug))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void olmayanOyunuDuzenlemek_404() throws Exception {
        mockMvc.perform(get("/admin/games/999999999/edit").cookie(admin)).andExpect(status().isNotFound());
    }

    @Test
    void yayinlaVeTaslagaAl_durumuDegistirir_herkeseGorunurlugunuEtkiler() throws Exception {
        String name = uniqueName("Toggle");
        long id = createGame(slug(name), name, "DRAFT");
        mockMvc.perform(get("/games/" + slug(name))).andExpect(status().isNotFound());

        mockMvc.perform(post("/admin/games/" + id + "/publish").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("select status from games where id = ?", String.class, id)).isEqualTo("PUBLISHED");
        mockMvc.perform(get("/games/" + slug(name))).andExpect(status().isOk());

        mockMvc.perform(post("/admin/games/" + id + "/unpublish").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.queryForObject("select status from games where id = ?", String.class, id)).isEqualTo("DRAFT");
        mockMvc.perform(get("/games/" + slug(name))).andExpect(status().isNotFound());
    }

    @Test
    void yayinlaVeTaslagaAl_idempotenttir() throws Exception {
        long id = createGame("idem-" + unique(), "Idem", "PUBLISHED");

        mockMvc.perform(post("/admin/games/" + id + "/publish").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection());

        assertThat(jdbc.queryForObject("select status from games where id = ?", String.class, id)).isEqualTo("PUBLISHED");
    }

    @Test
    void olmayanOyunuYayinlamak_404() throws Exception {
        mockMvc.perform(post("/admin/games/999999999/publish").with(csrf()).cookie(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminListesi_taslakVeYayinlanmisHepsiniGosterirVeAramaCalisir() throws Exception {
        String published = uniqueName("PubList");
        String draft = uniqueName("DraftList");
        createPublishedGame(published);
        createGame(slug(draft), draft, "DRAFT");

        mockMvc.perform(get("/admin/games").cookie(admin))
                .andExpect(content().string(containsString(published)))
                .andExpect(content().string(containsString(draft)));
        mockMvc.perform(get("/admin/games").param("q", "draftlist").cookie(admin))
                .andExpect(content().string(containsString(draft)))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(published))));
    }

    @Test
    void adminListesi_ozelKarakterliAramaPatlamaz() throws Exception {
        mockMvc.perform(get("/admin/games").param("q", "100%_!").cookie(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/games").param("page", "-5").cookie(admin)).andExpect(status().isOk());
    }

    @Test
    void adminListesi_asiriBuyukSayfa_500Vermez() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/games").param("page", "2147483647").cookie(admin)).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }

    // ---- malformed date ----

    @Test
    void olusturmadaBozukTarih_500Vermez() throws Exception {
        MvcResult result = mockMvc.perform(create("Bad date game").param("releaseDate", "abc")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
        assertThat(count("select count(*) from games where name = 'Bad date game'")).isZero();
    }

    @Test
    void duzenlemedeBozukTarih_500Vermez() throws Exception {
        long id = createGame("bd-" + unique(), "Date game", "DRAFT");

        MvcResult result = mockMvc.perform(post("/admin/games/" + id).with(csrf()).cookie(admin)
                .param("name", "Date game").param("developerName", "Dev").param("releaseDate", "abc")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
        assertThat(count("select count(*) from games where id = ? and release_date is null", id)).isEqualTo(1);
    }

    @Test
    void sayiOlmayanTurKimligi_500Vermez() throws Exception {
        MvcResult result = mockMvc.perform(create("Bad genre game").param("genreIds", "abc")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
        assertThat(count("select count(*) from games where name = 'Bad genre game'")).isZero();
    }


    @Test
    void olmayanTakvimGunu_500Vermez() throws Exception {
        MvcResult result = mockMvc.perform(create("Feb 30 game").param("releaseDate", "2024-02-30")).andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }

    // ---- cover ----

    @Test
    void gecerliPngKapak_medyaOlarakServisEdilir() throws Exception {
        long id = createGame("cover-" + unique(), "Cover game", "DRAFT");
        byte[] png = pngBytes();

        upload(id, "my cover.png", "image/png", png);

        String key = coverKey(id);
        assertThat(key).matches("[a-f0-9-]{36}\\.png").doesNotContain("cover");
        Map<String, Object> media = jdbc.queryForMap("select content_type, size_bytes, width, height, uploader_id "
                + "from media where storage_key = ?", key);
        assertThat(media.get("content_type")).isEqualTo("image/png");
        assertThat(((Number) media.get("size_bytes")).intValue()).isEqualTo(png.length);
        assertThat(media.get("width")).isEqualTo(2);
        assertThat(media.get("uploader_id")).isEqualTo(adminUser.id());

        MvcResult served = mockMvc.perform(get("/media/" + key))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andReturn();
        assertThat(served.getResponse().getContentAsByteArray()).isEqualTo(png);
    }

    @Test
    void kapak_duzenlemeSayfasindaVeOyunSayfasindaGorunur() throws Exception {
        String name = uniqueName("CoverShown");
        long id = createGame(slug(name), name, "PUBLISHED");
        upload(id, "c.png", "image/png", pngBytes());
        String key = coverKey(id);

        mockMvc.perform(get("/games/" + slug(name))).andExpect(content().string(containsString("/media/" + key)));
        mockMvc.perform(get("/games").cookie(admin)).andExpect(content().string(containsString("/media/" + key)));
        mockMvc.perform(get("/admin/games/" + id + "/edit").cookie(admin))
                .andExpect(content().string(containsString("/media/" + key)));
    }

    @Test
    void jpegKapak_jpegOlarakServisEdilir() throws Exception {
        long id = createGame("cover-" + unique(), "Jpeg game", "DRAFT");

        upload(id, "c.jpg", "image/jpeg", jpegBytes());

        String key = coverKey(id);
        assertThat(key).endsWith(".jpg");
        mockMvc.perform(get("/media/" + key)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"));
    }

    @Test
    void pngUzantiliMetinDosyasi_hataVerirVeMedyaKaydiOlmaz() throws Exception {
        long id = createGame("cover-" + unique(), "Fake cover game", "DRAFT");

        MvcResult result = upload(id, "fake.png", "image/png",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/admin/games/" + id + "/edit?coverError=media.error.type");
        assertThat(count("select count(*) from media")).isZero();
        assertThat(count("select count(*) from games where id = ? and cover_media_id is null", id)).isEqualTo(1);
        mockMvc.perform(get("/admin/games/" + id + "/edit").param("coverError", "media.error.type").cookie(admin))
                .andExpect(content().string(containsString("Only PNG, JPEG and WebP images are accepted.")));
    }

    @Test
    void gifVeSvgKapak_reddedilir() throws Exception {
        long id = createGame("cover-" + unique(), "Gif game", "DRAFT");

        upload(id, "a.gif", "image/gif", new byte[] {'G', 'I', 'F', '8', '9', 'a', 1, 0, 1, 0, 0, 0});
        upload(id, "a.svg", "image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(StandardCharsets.UTF_8));

        assertThat(count("select count(*) from media")).isZero();
    }

    @Test
    void bosDosya_hataVerir() throws Exception {
        long id = createGame("cover-" + unique(), "Empty cover game", "DRAFT");

        MvcResult result = upload(id, "empty.png", "image/png", new byte[0]);

        assertThat(result.getResponse().getRedirectedUrl()).endsWith("coverError=media.error.empty");
        assertThat(count("select count(*) from media")).isZero();
    }

    @Test
    void ikiMbUstuDosya_hataVerir() throws Exception {
        long id = createGame("cover-" + unique(), "Big cover game", "DRAFT");

        MvcResult result = upload(id, "big.png", "image/png", new byte[2 * 1024 * 1024 + 1]);

        assertThat(result.getResponse().getRedirectedUrl()).endsWith("coverError=media.error.toolarge");
        assertThat(count("select count(*) from media")).isZero();
    }

    @Test
    void kapakDosyasiGonderilmezse_5xxVermez() throws Exception {
        long id = createGame("cover-" + unique(), "No file game", "DRAFT");

        MvcResult result = mockMvc.perform(multipart("/admin/games/" + id + "/cover").with(csrf()).cookie(admin))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isLessThan(500);
    }

    @Test
    void duzenlemeSayfasi_bilinmeyenCoverErrorDegeriniYansitmaz() throws Exception {
        long id = createGame("cover-" + unique(), "Xss game", "DRAFT");

        mockMvc.perform(get("/admin/games/" + id + "/edit").param("coverError", "<script>alert(1)</script>").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("<script>alert(1)"))));
    }

    @Test
    void kapakDegisince_eskiMedyaSatiriVeDosyasiSilinir() throws Exception {
        long id = createGame("cover-" + unique(), "Replace cover game", "DRAFT");
        upload(id, "first.png", "image/png", pngBytes());
        String firstKey = coverKey(id);
        long firstMediaId = jdbc.queryForObject("select id from media where storage_key = ?", Long.class, firstKey);
        mockMvc.perform(get("/media/" + firstKey)).andExpect(status().isOk());

        upload(id, "second.jpg", "image/jpeg", jpegBytes());

        String secondKey = coverKey(id);
        assertThat(secondKey).isNotEqualTo(firstKey).endsWith(".jpg");
        assertThat(count("select count(*) from media where id = ?", firstMediaId)).isZero();
        assertThat(count("select count(*) from media")).isEqualTo(1);
        mockMvc.perform(get("/media/" + firstKey)).andExpect(status().isNotFound());
        mockMvc.perform(get("/media/" + secondKey)).andExpect(status().isOk());
    }

    @Test
    void basarisizKapakDegisimi_mevcutKapagiKorur() throws Exception {
        long id = createGame("cover-" + unique(), "Keep cover game", "DRAFT");
        upload(id, "first.png", "image/png", pngBytes());
        String firstKey = coverKey(id);

        upload(id, "fake.png", "image/png", "not an image".getBytes(StandardCharsets.UTF_8));

        assertThat(coverKey(id)).isEqualTo(firstKey);
        mockMvc.perform(get("/media/" + firstKey)).andExpect(status().isOk());
    }

    @Test
    void olmayanOyunaKapakYuklemek_404VeMedyaYok() throws Exception {
        MvcResult result = upload(999999999L, "a.png", "image/png", pngBytes());

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(count("select count(*) from media")).isZero();
    }
}

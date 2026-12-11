package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.semiheren.lorecaravan.catalog.CatalogApi;
import com.semiheren.lorecaravan.shared.media.MediaService;
import com.semiheren.lorecaravan.shared.media.MediaStorage;
import com.semiheren.lorecaravan.shared.media.StoredMedia;

/** Regression tests for the catalog/media review fixes (type mismatches, races, transactions, API, links). */
class CatalogFixesTests extends CatalogIntegrationTestBase {

    @Autowired CatalogApi catalogApi;
    @Autowired MediaService mediaService;
    @Autowired MediaStorage mediaStorage;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired Environment environment;

    private TestUser adminUser;
    private Cookie admin;

    @BeforeEach
    void admin() {
        adminUser = createAdmin();
        admin = adminCookie(adminUser);
    }

    // ---- type mismatch becomes a field error ----

    @Test
    void bozukTarih_200VeAlanHatasiVerir_digerAlanlarKorunur() throws Exception {
        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin).param("name", "Kept name")
                        .param("developerName", "Kept dev").param("releaseDate", "abc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a valid date (YYYY-MM-DD).")))
                .andExpect(content().string(containsString("Kept name")))
                .andExpect(content().string(containsString("Kept dev")));
        assertThat(count("select count(*) from games where name = 'Kept name'")).isZero();
    }

    @Test
    void sayiOlmayanTurKimligi_200VeHataMesajiVerir() throws Exception {
        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin).param("name", "Genre keeper")
                        .param("developerName", "Dev").param("genreIds", "abc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Select valid genres.")))
                .andExpect(content().string(containsString("Genre keeper")));
    }

    @Test
    void duzenlemedeBozukTarih_200VeHataMesajiVerir() throws Exception {
        long id = createGame("td-" + unique(), "Edit keeper", "DRAFT");

        mockMvc.perform(post("/admin/games/" + id).with(csrf()).cookie(admin).param("name", "Edit keeper")
                        .param("developerName", "Dev").param("releaseDate", "2024-02-30"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a valid date (YYYY-MM-DD).")));
    }

    @Test
    void bozukYamaTarihi_200VeHataMesajiVerir() throws Exception {
        long id = createGame("pt-" + unique(), "Patch game", "DRAFT");

        mockMvc.perform(post("/admin/games/" + id + "/patches").with(csrf()).cookie(admin).param("version", "7.7")
                        .param("releasedAt", "abc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a valid date (YYYY-MM-DD).")))
                .andExpect(content().string(containsString("7.7")));
    }

    // ---- paging, ordering, links ----

    @Test
    void ayniAdliOyunlar_sayfalarArasindaTekrarVeKayipOlmaz() throws Exception {
        List<String> slugs = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            String slug = "same-" + i + "-" + unique();
            slugs.add(slug);
            createGame(slug, "Same name", "PUBLISHED");
        }
        Set<String> seen = new HashSet<>();
        for (int page = 0; page < 2; page++) {
            String html = body(mockMvc.perform(get("/games").param("page", String.valueOf(page))).andReturn());
            Matcher matcher = Pattern.compile("/games/(same-\\d+-[a-f0-9]+)").matcher(html);
            while (matcher.find()) {
                assertThat(seen.add(matcher.group(1))).as("duplicate " + matcher.group(1)).isTrue();
            }
        }
        assertThat(seen).containsExactlyInAnyOrderElementsOf(slugs);
    }

    @Test
    void sayfalamaBaglantilari_bosFiltreParametresiUretmez() throws Exception {
        for (int i = 0; i < 30; i++) {
            createGame("lnk-" + i + "-" + unique(), "Link game " + i, "PUBLISHED");
        }

        String html = body(mockMvc.perform(get("/games")).andExpect(status().isOk()).andReturn());

        assertThat(html).contains("/games?sort=name&amp;page=1").doesNotContain("genre=&").doesNotContain("platform=&")
                .doesNotContain("mmorpg=&");
    }

    // ---- uploads ----

    @Test
    void ikiIleBesMbArasiDosya_alanHatasiVerir_medyaKaydiOlmaz() throws Exception {
        long id = createGame("big-" + unique(), "Three MB game", "DRAFT");

        MvcResult result = mockMvc.perform(multipart("/admin/games/" + id + "/cover")
                .file(new MockMultipartFile("file", "big.png", "image/png", new byte[3 * 1024 * 1024]))
                .with(csrf()).cookie(admin)).andReturn();

        assertThat(result.getResponse().getStatus()).isBetween(300, 399);
        assertThat(result.getResponse().getRedirectedUrl()).endsWith("coverError=media.error.toolarge");
        assertThat(count("select count(*) from media")).isZero();
        mockMvc.perform(get("/admin/games/" + id + "/edit").param("coverError", "media.error.toolarge").cookie(admin))
                .andExpect(content().string(containsString("The image is larger than 2 MB.")));
    }

    @Test
    void multipartVeTomcatSiniri_ayarlanmistir() {
        assertThat(environment.getProperty("spring.servlet.multipart.max-file-size")).isEqualTo("5MB");
        assertThat(environment.getProperty("spring.servlet.multipart.max-request-size")).isEqualTo("6MB");
        assertThat(environment.getProperty("server.tomcat.max-swallow-size")).isEqualTo("10MB");
    }

    // ---- file deletion vs. transactions ----

    private StoredMedia uploadCommitted() {
        return mediaService.upload(new MockMultipartFile("file", "a.png", "image/png", pngBytes()), adminUser.id());
    }

    @Test
    void silmeRollbackOlursa_dosyaDiskteKalir() {
        StoredMedia stored = uploadCommitted();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        try {
            tx.executeWithoutResult(status -> {
                mediaService.delete(stored.id());
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            // rolled back
        }

        assertThat(mediaStorage.load(stored.key())).isPresent();
        assertThat(count("select count(*) from media where id = ?", stored.id())).isEqualTo(1);
    }

    @Test
    void silmeCommitOlursa_dosyaCommitSonrasiSilinir() {
        StoredMedia stored = uploadCommitted();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            mediaService.delete(stored.id());
            assertThat(mediaStorage.load(stored.key())).as("file still there before commit").isPresent();
        });

        assertThat(mediaStorage.load(stored.key())).isEmpty();
        assertThat(count("select count(*) from media where id = ?", stored.id())).isZero();
    }

    @Test
    void yuklemeRollbackOlursa_yeniDosyaYetimKalmaz() {
        String[] key = new String[1];
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                key[0] = uploadCommitted().key();
                assertThat(mediaStorage.load(key[0])).isPresent();
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            // rolled back
        }

        assertThat(mediaStorage.load(key[0])).isEmpty();
        assertThat(count("select count(*) from media")).isZero();
    }

    // ---- CatalogApi.latestPatch ----

    @Test
    void latestPatch_taslakOyunIcinBosDoner_yayindaOlanIcinYamayiVerir() {
        long draft = createGame("lp-d-" + unique(), "Draft patched", "DRAFT", true, null);
        long published = createGame("lp-p-" + unique(), "Published patched", "PUBLISHED", true, null);
        addPatch(draft, "1.0", LocalDate.of(2025, 1, 1));
        addPatch(published, "2.0", LocalDate.of(2025, 2, 1));

        assertThat(catalogApi.latestPatch(draft)).isEmpty();
        assertThat(catalogApi.latestPatch(published)).hasValueSatisfying(p -> assertThat(p.version()).isEqualTo("2.0"));
    }

    // ---- races ----

    private <T> List<T> runConcurrently(int threads, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void ayniTalebiIkiAdminOnaylarsa_tekOyunOlusur() throws Exception {
        TestUser requester = createActiveUser();
        String name = uniqueName("Race");
        long requestId = createRequest(requester.id(), name);
        TestUser second = createAdmin();
        Cookie secondCookie = adminCookie(second);

        runConcurrently(2, () -> mockMvc.perform(post("/admin/games").with(csrf())
                .cookie(Thread.currentThread().getId() % 2 == 0 ? admin : secondCookie)
                .param("name", name).param("developerName", "Dev").param("requestId", String.valueOf(requestId)))
                .andReturn().getResponse().getStatus());

        assertThat(count("select count(*) from games where name = ?", name)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select status from game_requests where id = ?", String.class, requestId))
                .isEqualTo("APPROVED");
    }

    @Test
    void islenmisTalepIkinciKezOnaylanamaz() throws Exception {
        TestUser requester = createActiveUser();
        String name = uniqueName("Twice");
        long requestId = createRequest(requester.id(), name);

        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin).param("name", name)
                .param("developerName", "Dev").param("requestId", String.valueOf(requestId)))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin).param("name", name + " again")
                .param("developerName", "Dev").param("requestId", String.valueOf(requestId)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("redirect"))));

        assertThat(count("select count(*) from games where name like ?", name + "%")).isEqualTo(1);
    }

    @Test
    void esZamanliTalepler_gunlukSiniriAsmaz() throws Exception {
        TestUser user = createActiveUser();

        runConcurrently(8, () -> mockMvc.perform(post("/games/request").with(csrf()).cookie(userCookie(user))
                .param("name", "Limit " + unique())).andReturn().getResponse().getStatus());

        assertThat(count("select count(*) from game_requests where requester_id = ?", user.id())).isEqualTo(5);
    }

    // ---- CatalogApi.classNames ----

    @Test
    void classNames_birSorgudaIsimleriDoner_bilinmeyenIdYokSayilir() {
        long game = createGame("cn-" + unique(), "Class names", "PUBLISHED", true, null);
        long warrior = jdbc.queryForObject(
                "insert into game_classes (game_id, slug, name) values (?, 'warrior', 'Warrior') returning id",
                Long.class, game);
        long mage = jdbc.queryForObject(
                "insert into game_classes (game_id, slug, name) values (?, 'mage', 'Mage') returning id",
                Long.class, game);

        assertThat(catalogApi.classNames(List.of(warrior, mage, 987654321L)))
                .containsEntry(warrior, "Warrior").containsEntry(mage, "Mage").hasSize(2);
        assertThat(catalogApi.classNames(List.of())).isEmpty();
    }
}

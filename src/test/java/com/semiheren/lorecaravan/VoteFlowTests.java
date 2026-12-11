package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Voting on builds and recipes: score, author reputation, permissions and concurrency. */
class VoteFlowTests extends BuildIntegrationTestBase {

    private Mmo game;
    private TestUser author;
    private TestUser voter;
    private Cookie voterCookie;
    private String title;
    private long buildId;

    @BeforeEach
    void setUp() {
        game = createMmo();
        author = createActiveUser();
        voter = createActiveUser();
        voterCookie = userCookie(voter);
        title = "Votable " + unique();
        buildId = insertBuild(game, author.id(), title);
    }

    private MockHttpServletRequestBuilder vote(long id, String value, Cookie cookie) {
        MockHttpServletRequestBuilder request = post("/engage/build/" + id + "/vote").with(csrf());
        if (value != null) {
            request.param("value", value);
        }
        return cookie == null ? request : request.cookie(cookie);
    }

    private long votesRows() {
        return count("select count(*) from votes where target_type = 'BUILD' and target_id = ?", buildId);
    }

    @Test
    void arti1_skorBirVeYazarItibariBirOlur_sayfayaYonlendirir() throws Exception {
        mockMvc.perform(vote(buildId, "1", voterCookie))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl(buildUrl(game, buildId, title)));

        assertThat(scoreOf(buildId)).isEqualTo(1);
        assertThat(reputationOf(author)).isEqualTo(1);
        assertThat(reputationOf(voter)).isZero();
        assertThat(votesRows()).isEqualTo(1);
    }

    @Test
    void eksi1eCevirme_skorEksi1_itibarEksi1() throws Exception {
        mockMvc.perform(vote(buildId, "1", voterCookie)).andExpect(status().isSeeOther());

        mockMvc.perform(vote(buildId, "-1", voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(buildId)).isEqualTo(-1);
        assertThat(reputationOf(author)).isEqualTo(-1);
        assertThat(votesRows()).isEqualTo(1);
    }

    @Test
    void oyuKaldirma_value0_skorVeItibarSifirlanir() throws Exception {
        mockMvc.perform(vote(buildId, "-1", voterCookie)).andExpect(status().isSeeOther());
        assertThat(scoreOf(buildId)).isEqualTo(-1);

        mockMvc.perform(vote(buildId, "0", voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(buildId)).isZero();
        assertThat(reputationOf(author)).isZero();
        assertThat(votesRows()).isZero();
    }

    @Test
    void ayniDegeriTekrarlamak_oyuKaldirir() throws Exception {
        mockMvc.perform(vote(buildId, "1", voterCookie)).andExpect(status().isSeeOther());
        mockMvc.perform(vote(buildId, "1", voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(buildId)).isZero();
        assertThat(reputationOf(author)).isZero();
        assertThat(votesRows()).isZero();
    }

    @Test
    void oyYokkenSifir_hicbirSeyDegistirmez() throws Exception {
        mockMvc.perform(vote(buildId, "0", voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(buildId)).isZero();
        assertThat(votesRows()).isZero();
    }

    @Test
    void farkliKullanicilarinOylariToplanir() throws Exception {
        TestUser second = createActiveUser();
        TestUser third = createActiveUser();

        mockMvc.perform(vote(buildId, "1", voterCookie));
        mockMvc.perform(vote(buildId, "1", userCookie(second)));
        mockMvc.perform(vote(buildId, "-1", userCookie(third)));

        assertThat(scoreOf(buildId)).isEqualTo(1);
        assertThat(reputationOf(author)).isEqualTo(1);
    }

    @Test
    void kendiBuildineOy_403_skorDegismez() throws Exception {
        mockMvc.perform(vote(buildId, "1", userCookie(author))).andExpect(status().isForbidden());

        assertThat(scoreOf(buildId)).isZero();
        assertThat(reputationOf(author)).isZero();
        assertThat(votesRows()).isZero();
    }

    @Test
    void anonimOy_loginSayfasinaYonlendirilir_htmxIcin401() throws Exception {
        mockMvc.perform(vote(buildId, "1", null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(vote(buildId, "1", null).header("HX-Request", "true"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("HX-Redirect", "/login"));

        assertThat(scoreOf(buildId)).isZero();
    }

    @Test
    void csrfOlmadanOy_403() throws Exception {
        mockMvc.perform(post("/engage/build/" + buildId + "/vote").param("value", "1").cookie(voterCookie))
                .andExpect(status().isForbidden());

        assertThat(scoreOf(buildId)).isZero();
    }

    @Test
    void gecersizDeger_400() throws Exception {
        for (String bad : new String[] {"2", "-2", "abc", "", "1.0", "99999999999"}) {
            mockMvc.perform(vote(buildId, bad, voterCookie)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(vote(buildId, null, voterCookie)).andExpect(status().isBadRequest());

        assertThat(votesRows()).isZero();
    }

    @Test
    void gecersizDeger_tarayicidaHtml400SayfasiDoner() throws Exception {
        mockMvc.perform(vote(buildId, "7", voterCookie).header("Accept", "text/html"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("text/html"));
    }

    @Test
    void gorunmezHedef_404() throws Exception {
        long deleted = insertBuild(game, author.id(), "Del " + unique(), game.classId(), game.patchId(), "PVE", 0,
                "DELETED", "0 seconds");
        long hidden = insertBuild(game, author.id(), "Hid " + unique(), game.classId(), game.patchId(), "PVE", 0,
                "HIDDEN", "0 seconds");

        mockMvc.perform(vote(deleted, "1", voterCookie)).andExpect(status().isNotFound());
        mockMvc.perform(vote(hidden, "1", voterCookie)).andExpect(status().isNotFound());
        mockMvc.perform(vote(987654321L, "1", voterCookie)).andExpect(status().isNotFound());
    }

    @Test
    void yayindanKalkanOyundakiBuild_oyAlmaz() throws Exception {
        jdbc.update("update games set status = 'DRAFT' where id = ?", game.id());

        mockMvc.perform(vote(buildId, "1", voterCookie)).andExpect(status().isNotFound());
    }

    @Test
    void bilinmeyenIcerikTuru_404_veTurYanlisIdBaskaTureAitse404() throws Exception {
        mockMvc.perform(post("/engage/wiki/" + buildId + "/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andExpect(status().isNotFound());
        mockMvc.perform(post("/engage/recipe/" + buildId + "/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andExpect(status().isNotFound());
    }

    @Test
    void turAdiBuyukKucukHarfeDuyarsiz() throws Exception {
        mockMvc.perform(post("/engage/BUILD/" + buildId + "/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(buildId)).isEqualTo(1);
    }

    @Test
    void sayiOlmayanId_500Vermez() throws Exception {
        int status = mockMvc.perform(post("/engage/build/abc/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andReturn().getResponse().getStatus();

        assertThat(status).isBetween(400, 499);
    }

    @Test
    void htmxOyu_oyKutusuParcasiniYeniSkorlaDoner() throws Exception {
        mockMvc.perform(vote(buildId, "1", voterCookie).header("HX-Request", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("engage-box")))
                .andExpect(content().string(containsString("Score: 1")));
    }

    @Test
    void detaySayfasi_oyVerenIcinSkoruVeAktifOyuGosterir_yazarIcinKendiIcerikNotunu() throws Exception {
        mockMvc.perform(vote(buildId, "1", voterCookie));

        mockMvc.perform(get(buildUrl(game, buildId, title)).cookie(voterCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Score: 1")))
                .andExpect(content().string(containsString("vote-active")));
        mockMvc.perform(get(buildUrl(game, buildId, title)).cookie(userCookie(author)))
                .andExpect(content().string(containsString("You cannot vote on your own content.")));
        mockMvc.perform(get(buildUrl(game, buildId, title)))
                .andExpect(content().string(containsString("Log in to vote")));
    }

    @Test
    void yazarsizBuildeOy_skorDegisirItibarYok() throws Exception {
        long orphan = insertBuild(game, null, "Orphan " + unique());

        mockMvc.perform(vote(orphan, "1", voterCookie)).andExpect(status().isSeeOther());

        assertThat(scoreOf(orphan)).isEqualTo(1);
    }

    // ---- recipes

    @Test
    void tarifOyu_tarifSkorunuVeYazarItibariniGunceller() throws Exception {
        long recipeId = insertRecipe(game, author.id(), "Elixir " + unique(), "Alchemy", game.patchId(),
                "PUBLISHED");

        mockMvc.perform(post("/engage/recipe/" + recipeId + "/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andExpect(status().isSeeOther());

        assertThat(count("select score from recipes where id = ?", recipeId)).isEqualTo(1);
        assertThat(reputationOf(author)).isEqualTo(1);

        mockMvc.perform(post("/engage/recipe/" + recipeId + "/vote").with(csrf()).param("value", "-1")
                .cookie(voterCookie)).andExpect(status().isSeeOther());

        assertThat(count("select score from recipes where id = ?", recipeId)).isEqualTo(-1);
        assertThat(reputationOf(author)).isEqualTo(-1);
        assertThat(scoreOf(buildId)).as("build score untouched").isZero();
    }

    @Test
    void kendiTarifineOy_403_silinmisTarife404() throws Exception {
        long own = insertRecipe(game, author.id(), "Own " + unique(), "Alchemy", game.patchId(), "PUBLISHED");
        long gone = insertRecipe(game, author.id(), "Gone " + unique(), "Alchemy", game.patchId(), "DELETED");

        mockMvc.perform(post("/engage/recipe/" + own + "/vote").with(csrf()).param("value", "1")
                .cookie(userCookie(author))).andExpect(status().isForbidden());
        mockMvc.perform(post("/engage/recipe/" + gone + "/vote").with(csrf()).param("value", "1")
                .cookie(voterCookie)).andExpect(status().isNotFound());
    }

    // ---- concurrency

    private List<Integer> runConcurrently(List<java.util.concurrent.Callable<Integer>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (var task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void onFarkliKullanicininEszamanliOyu_skorOnVeItibarOnOlur() throws Exception {
        List<java.util.concurrent.Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Cookie cookie = userCookie(createActiveUser());
            tasks.add(() -> mockMvc.perform(vote(buildId, "1", cookie)).andReturn().getResponse().getStatus());
        }

        List<Integer> statuses = runConcurrently(tasks);

        assertThat(statuses).containsOnly(303);
        assertThat(scoreOf(buildId)).isEqualTo(10);
        assertThat(reputationOf(author)).isEqualTo(10);
        assertThat(votesRows()).isEqualTo(10);
    }

    @Test
    void ayniKullanicininEszamanliTekrarOylari_skorOyTablosuylaTutarlidir() throws Exception {
        List<java.util.concurrent.Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> mockMvc.perform(vote(buildId, "1", voterCookie)).andReturn().getResponse().getStatus());
        }

        List<Integer> statuses = runConcurrently(tasks);

        assertThat(statuses).containsOnly(303);
        long sumOfVotes = count("select coalesce(sum(value), 0) from votes where target_type = 'BUILD' "
                + "and target_id = ?", buildId);
        assertThat(scoreOf(buildId)).isEqualTo(sumOfVotes);
        assertThat(reputationOf(author)).isEqualTo(sumOfVotes);
        assertThat(votesRows()).isLessThanOrEqualTo(1);
    }

    @Test
    void eszamanliKarisikOylar_skorOyToplaminaEsittir() throws Exception {
        List<java.util.concurrent.Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Cookie cookie = userCookie(createActiveUser());
            String value = i % 3 == 0 ? "-1" : "1";
            tasks.add(() -> mockMvc.perform(vote(buildId, value, cookie)).andReturn().getResponse().getStatus());
        }

        runConcurrently(tasks);

        long sumOfVotes = count("select coalesce(sum(value), 0) from votes where target_type = 'BUILD' "
                + "and target_id = ?", buildId);
        assertThat(sumOfVotes).isEqualTo(6 - 4);
        assertThat(scoreOf(buildId)).isEqualTo(sumOfVotes);
        assertThat(reputationOf(author)).isEqualTo(sumOfVotes);
    }

    @Test
    void anonimGoruntuleyici_oyKutusundaLoginLinkiGorur_yorumListesiAcik() throws Exception {
        mockMvc.perform(get(buildUrl(game, buildId, title)))
                .andExpect(content().string(containsString("/login?next=")));
        mockMvc.perform(get("/engage/build/" + buildId + "/comments"))
                .andExpect(status().isOk());
    }

    // ---- review fixes

    @Test
    void htmxIleKendiBuildineOy_403VeFlashAlaninaHataParcasi() throws Exception {
        mockMvc.perform(vote(buildId, "1", userCookie(author)).header("HX-Request", "true"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("HX-Retarget", "#flash"))
                .andExpect(header().string("HX-Reswap", "innerHTML"))
                .andExpect(content().string(containsString("role=\"alert\"")))
                .andExpect(content().string(containsString("You are not allowed to do this.")));
        assertThat(votesRows()).isZero();
    }

    @Test
    void htmxOlmayanHedef_404HataParcasi_htmxOlmayanIstekDegismez() throws Exception {
        mockMvc.perform(vote(987654321L, "1", voterCookie).header("HX-Request", "true"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("HX-Retarget", "#flash"))
                .andExpect(content().string(containsString("could not be found")));
        mockMvc.perform(vote(987654321L, "1", voterCookie))
                .andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("HX-Retarget"))
                .andExpect(content().contentType("application/json"))
                .andExpect(content().string(containsString("\"status\":404")));
    }

    @Test
    void layoutta_flashAlaniVar() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"flash\"")))
                .andExpect(content().string(containsString("aria-live=\"polite\"")));
    }

    @Test
    void ayniKullanicininIkiEszamanliAyniOyu_skorOyTablosuylaTutarli_asla_eksiyeDusmez() throws Exception {
        List<java.util.concurrent.Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> mockMvc.perform(vote(buildId, "1", voterCookie)).andReturn().getResponse().getStatus());
        }

        assertThat(runConcurrently(tasks)).containsOnly(303);

        long sumOfVotes = count("select coalesce(sum(value), 0) from votes where target_type = 'BUILD' "
                + "and target_id = ?", buildId);
        assertThat(scoreOf(buildId)).isEqualTo(sumOfVotes).isBetween(0L, 1L);
        // the deterministic double-click case (insert race lost, same value) is covered by VoteServiceTest
    }
}

package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** "Request a missing game": access, validation, daily limit, duplicates and the member's own list. */
class GameRequestFlowTests extends CatalogIntegrationTestBase {

    private MockHttpServletRequestBuilder submit(TestUser user, String name, String links, String note) {
        MockHttpServletRequestBuilder request = post("/games/request").with(csrf()).cookie(userCookie(user))
                .param("name", name);
        if (links != null) {
            request.param("links", links);
        }
        if (note != null) {
            request.param("note", note);
        }
        return request;
    }

    private long requestCount(long userId) {
        return count("select count(*) from game_requests where requester_id = ?", userId);
    }

    @Test
    void anonimFormSayfasi_loginYonlendirmesi() throws Exception {
        mockMvc.perform(get("/games/request"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fgames%2Frequest"));
    }

    @Test
    void anonimTalepGonderme_loginYonlendirmesiVeKayitYok() throws Exception {
        String name = uniqueName("Anon");

        mockMvc.perform(post("/games/request").with(csrf()).param("name", name))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(count("select count(*) from game_requests where name = ?", name)).isZero();
    }

    @Test
    void anonimBenimTaleplerim_loginYonlendirmesi() throws Exception {
        mockMvc.perform(get("/games/requests/mine"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fgames%2Frequests%2Fmine"));
    }

    @Test
    void girisliKullanici_formSayfasiniGorur() throws Exception {
        mockMvc.perform(get("/games/request").cookie(userCookie(createActiveUser())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"name\"")));
    }

    @Test
    void gecerliTalep_kaydedilirPendingOlurVeTesekkurSayfasinaYonlenir() throws Exception {
        TestUser user = createActiveUser();
        String name = uniqueName("Wanted");

        mockMvc.perform(submit(user, "  " + name + "  ", "https://example.com/a\n\nhttp://example.com/b", "please add"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/games/request/thanks"));

        Map<String, Object> row = jdbc.queryForMap(
                "select name, status, links, note, requester_id from game_requests where requester_id = ?", user.id());
        assertThat(row.get("name")).isEqualTo(name);
        assertThat(row.get("status")).isEqualTo("PENDING");
        assertThat(row.get("links")).isEqualTo("https://example.com/a\nhttp://example.com/b");
        assertThat(row.get("note")).isEqualTo("please add");
        mockMvc.perform(get("/games/request/thanks").cookie(userCookie(user))).andExpect(status().isOk());
    }

    @Test
    void linkVeNotOlmadanTalep_kabulEdilir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(submit(user, uniqueName("Minimal"), null, null))
                .andExpect(status().is3xxRedirection());

        assertThat(requestCount(user.id())).isEqualTo(1);
    }

    @Test
    void csrfOlmadanTalep_403() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(post("/games/request").cookie(userCookie(user)).param("name", "NoCsrf Game"))
                .andExpect(status().isForbidden());

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void gecersizLink_formHatasiVerirVeKayitOlmaz() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(submit(user, uniqueName("Bad"), "javascript:alert(1)", null))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter at most 5 links")));

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void altiLink_formHatasiVerir() throws Exception {
        TestUser user = createActiveUser();
        String links = "https://1.com\nhttps://2.com\nhttps://3.com\nhttps://4.com\nhttps://5.com\nhttps://6.com";

        mockMvc.perform(submit(user, uniqueName("Many"), links, null))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter at most 5 links")));

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void cokUzunNot_formHatasiVerir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(submit(user, uniqueName("Note"), null, "x".repeat(1001)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Note must be at most 1000 characters long.")));

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void tamBinKarakterlikNot_kabulEdilir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(submit(user, uniqueName("Note"), null, "x".repeat(1000)))
                .andExpect(status().is3xxRedirection());

        assertThat(requestCount(user.id())).isEqualTo(1);
    }

    @Test
    void bosVeyaTekHarfliAd_formHatasiVerir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(submit(user, "   ", null, null)).andExpect(status().isOk())
                .andExpect(content().string(containsString("This field is required.")));
        mockMvc.perform(submit(user, "A", null, null)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Name must be 2 to 200 characters long.")));

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void yirmiDortSaattte_altinciTalepReddedilir() throws Exception {
        TestUser user = createActiveUser();
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(submit(user, uniqueName("Limit" + i + "_"), null, null))
                    .andExpect(status().is3xxRedirection());
        }

        mockMvc.perform(submit(user, uniqueName("Limit6_"), null, null))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You can send at most 5 requests per 24 hours")));

        assertThat(requestCount(user.id())).isEqualTo(5);
    }

    @Test
    void limit_baskaKullaniciyiEtkilemezVeEskiTaleplerSayilmaz() throws Exception {
        TestUser busy = createActiveUser();
        for (int i = 0; i < 5; i++) {
            createRequest(busy.id(), uniqueName("Busy"));
        }
        TestUser other = createActiveUser();

        mockMvc.perform(submit(other, uniqueName("Other"), null, null)).andExpect(status().is3xxRedirection());

        // requests older than 24 hours no longer count
        jdbc.update("update game_requests set created_at = now() - interval '25 hours' where requester_id = ?", busy.id());
        mockMvc.perform(submit(busy, uniqueName("Again"), null, null)).andExpect(status().is3xxRedirection());
    }

    @Test
    void ayniAdliYayinlanmisOyunVarsa_uyariGosterilirVeKayitOlmaz() throws Exception {
        TestUser user = createActiveUser();
        String name = uniqueName("Existing");
        createPublishedGame(name);

        mockMvc.perform(submit(user, name.toUpperCase(), null, null))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("already exists")))
                .andExpect(content().string(containsString("href=\"/games/" + slug(name) + "\"")));

        assertThat(requestCount(user.id())).isZero();
    }

    @Test
    void ayniAdliTaslakOyun_talebiEngellemez() throws Exception {
        TestUser user = createActiveUser();
        String name = uniqueName("DraftOnly");
        createGame(slug(name), name, "DRAFT");

        mockMvc.perform(submit(user, name, null, null)).andExpect(status().is3xxRedirection());

        assertThat(requestCount(user.id())).isEqualTo(1);
    }

    @Test
    void benimTaleplerim_yalnizcaKendiTaleplerimiGosterir() throws Exception {
        TestUser alice = createActiveUser();
        TestUser bob = createActiveUser();
        String aliceGame = uniqueName("AliceGame");
        String bobGame = uniqueName("BobGame");
        createRequest(alice.id(), aliceGame);
        createRequest(bob.id(), bobGame);

        mockMvc.perform(get("/games/requests/mine").cookie(userCookie(alice)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(aliceGame)))
                .andExpect(content().string(containsString("Pending")))
                .andExpect(content().string(not(containsString(bobGame))));
    }

    @Test
    void benimTaleplerim_talepYokkenBosMesajGosterir() throws Exception {
        mockMvc.perform(get("/games/requests/mine").cookie(userCookie(createActiveUser())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You have not requested any games yet.")));
    }

    @Test
    void reddedilenTalep_inceleme_notuylaListelenir() throws Exception {
        TestUser user = createActiveUser();
        String name = uniqueName("Rejected");
        long id = createRequest(user.id(), name);
        jdbc.update("update game_requests set status = 'REJECTED', review_note = 'already covered elsewhere' where id = ?",
                id);

        mockMvc.perform(get("/games/requests/mine").cookie(userCookie(user)))
                .andExpect(content().string(containsString("Rejected")))
                .andExpect(content().string(containsString("already covered elsewhere")));
    }
}

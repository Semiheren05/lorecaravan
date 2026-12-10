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

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Admin review of game requests: approve (prefilled new-game form) and reject. */
class AdminRequestReviewTests extends CatalogIntegrationTestBase {

    private TestUser adminUser;
    private Cookie admin;
    private TestUser requester;

    @BeforeEach
    void setUp() {
        adminUser = createAdmin();
        admin = adminCookie(adminUser);
        requester = createActiveUser();
    }

    private Map<String, Object> requestRow(long id) {
        return jdbc.queryForMap("select status, review_note, created_game_id, reviewer_id, reviewed_at "
                + "from game_requests where id = ?", id);
    }

    @Test
    void bekleyenTalepler_onayBaglantisiylaListelenir() throws Exception {
        String name = uniqueName("Pending");
        long id = createRequest(requester.id(), name);
        jdbc.update("update game_requests set links = 'https://example.com/x', note = 'my note' where id = ?", id);

        mockMvc.perform(get("/admin/game-requests").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)))
                .andExpect(content().string(containsString("/admin/games/new?requestId=" + id)))
                .andExpect(content().string(containsString(requester.username())))
                .andExpect(content().string(containsString("https://example.com/x")))
                .andExpect(content().string(containsString("my note")));
    }

    @Test
    void islenmisTalepler_bekleyenlerListesindeGorunmez() throws Exception {
        String name = uniqueName("Done");
        long id = createRequest(requester.id(), name);
        jdbc.update("update game_requests set status = 'REJECTED' where id = ?", id);

        mockMvc.perform(get("/admin/game-requests").cookie(admin))
                .andExpect(content().string(not(containsString(name))));
    }

    @Test
    void onayBaglantisi_taleptenOnDoldurulmusFormAcar() throws Exception {
        String name = uniqueName("Prefill");
        long id = createRequest(requester.id(), name);

        mockMvc.perform(get("/admin/games/new").param("requestId", String.valueOf(id)).cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + name + "\"")))
                .andExpect(content().string(containsString("name=\"requestId\"")))
                .andExpect(content().string(containsString("value=\"" + id + "\"")))
                .andExpect(content().string(containsString("Requested by: " + requester.username())));
    }

    @Test
    void islenmisTalepIcinOnayFormu_listeyeYonlendirir() throws Exception {
        long id = createRequest(requester.id(), uniqueName("Closed"));
        jdbc.update("update game_requests set status = 'APPROVED' where id = ?", id);

        mockMvc.perform(get("/admin/games/new").param("requestId", String.valueOf(id)).cookie(admin))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/game-requests"));
    }

    @Test
    void olmayanTalepIcinOnayFormu_404() throws Exception {
        mockMvc.perform(get("/admin/games/new").param("requestId", "999999999").cookie(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void oyunKaydedilince_talepApprovedOlurVeOlusanOyunaBaglanir() throws Exception {
        String name = uniqueName("Approve");
        long id = createRequest(requester.id(), name);

        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin)
                        .param("requestId", String.valueOf(id)).param("name", name).param("developerName", "Studio"))
                .andExpect(status().is3xxRedirection());

        long gameId = jdbc.queryForObject("select id from games where name = ?", Long.class, name);
        Map<String, Object> row = requestRow(id);
        assertThat(row.get("status")).isEqualTo("APPROVED");
        assertThat(row.get("created_game_id")).isEqualTo(gameId);
        assertThat(row.get("reviewer_id")).isEqualTo(adminUser.id());
        assertThat(row.get("reviewed_at")).isNotNull();
        mockMvc.perform(get("/games/requests/mine").cookie(userCookie(requester)))
                .andExpect(content().string(containsString("Approved")));
    }

    @Test
    void onaylanmisTalepIkinciKezOnaylanamaz_oyunOlusmaz() throws Exception {
        String name = uniqueName("Twice");
        long id = createRequest(requester.id(), name);
        jdbc.update("update game_requests set status = 'REJECTED' where id = ?", id);

        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin)
                        .param("requestId", String.valueOf(id)).param("name", name).param("developerName", "Studio"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This request is no longer pending.")));

        assertThat(count("select count(*) from games where name = ?", name)).isZero();
        assertThat(requestRow(id).get("status")).isEqualTo("REJECTED");
    }

    @Test
    void gecersizFormla_talepBekliyorKalir() throws Exception {
        long id = createRequest(requester.id(), uniqueName("Invalid"));

        mockMvc.perform(post("/admin/games").with(csrf()).cookie(admin)
                        .param("requestId", String.valueOf(id)).param("name", "Valid name").param("developerName", ""))
                .andExpect(status().isOk());

        assertThat(requestRow(id).get("status")).isEqualTo("PENDING");
        assertThat(count("select count(*) from games where name = 'Valid name'")).isZero();
    }

    @Test
    void ret_durumuRejectedYaparVeNotuKaydeder() throws Exception {
        String name = uniqueName("Reject");
        long id = createRequest(requester.id(), name);

        mockMvc.perform(post("/admin/game-requests/" + id + "/reject").with(csrf()).cookie(admin)
                        .param("reviewNote", "  Out of scope  "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/game-requests"));

        Map<String, Object> row = requestRow(id);
        assertThat(row.get("status")).isEqualTo("REJECTED");
        assertThat(row.get("review_note")).isEqualTo("Out of scope");
        assertThat(row.get("reviewer_id")).isEqualTo(adminUser.id());
        assertThat(row.get("created_game_id")).isNull();
        mockMvc.perform(get("/games/requests/mine").cookie(userCookie(requester)))
                .andExpect(content().string(containsString("Out of scope")));
    }

    @Test
    void notsuzRet_kabulEdilir() throws Exception {
        long id = createRequest(requester.id(), uniqueName("Reject"));

        mockMvc.perform(post("/admin/game-requests/" + id + "/reject").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection());

        assertThat(requestRow(id).get("status")).isEqualTo("REJECTED");
        assertThat(requestRow(id).get("review_note")).isNull();
    }

    @Test
    void besYuzKarakterdenUzunRetNotu_hataVerirVeTalepBekler() throws Exception {
        long id = createRequest(requester.id(), uniqueName("Reject"));

        mockMvc.perform(post("/admin/game-requests/" + id + "/reject").with(csrf()).cookie(admin)
                        .param("reviewNote", "n".repeat(501)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Review note must be at most 500 characters long.")));

        assertThat(requestRow(id).get("status")).isEqualTo("PENDING");
    }

    @Test
    void zatenIslenmisTalebiTekrarReddetmek_durumuDegistirmezVeHataVermez() throws Exception {
        long id = createRequest(requester.id(), uniqueName("Reject"));
        mockMvc.perform(post("/admin/game-requests/" + id + "/reject").with(csrf()).cookie(admin)
                .param("reviewNote", "first"));

        mockMvc.perform(post("/admin/game-requests/" + id + "/reject").with(csrf()).cookie(admin)
                        .param("reviewNote", "second"))
                .andExpect(status().is3xxRedirection());

        assertThat(requestRow(id).get("review_note")).isEqualTo("first");
    }

    @Test
    void olmayanTalebiReddetmek_404() throws Exception {
        mockMvc.perform(post("/admin/game-requests/999999999/reject").with(csrf()).cookie(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void talepSahibiHesabiSilinmisse_listeYineDeAcilir() throws Exception {
        String name = uniqueName("Orphan");
        long id = createRequest(requester.id(), name);
        jdbc.update("update game_requests set requester_id = null where id = ?", id);

        mockMvc.perform(get("/admin/game-requests").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(name)));
    }
}

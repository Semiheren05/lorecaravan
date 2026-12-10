package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

/** /admin/** is for ADMIN only: anonymous -> login, USER -> 403, ADMIN -> 200. */
class AdminAccessTests extends CatalogIntegrationTestBase {

    @ParameterizedTest
    @ValueSource(strings = {"/admin", "/admin/games", "/admin/game-requests", "/admin/games/new"})
    void anonim_loginSayfasinaYonlendirilir(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=" + java.net.URLEncoder.encode(path,
                        java.nio.charset.StandardCharsets.UTF_8)));
    }

    @Test
    void anonimHtmx_401Doner() throws Exception {
        mockMvc.perform(get("/admin").header("HX-Request", "true"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("HX-Redirect", "/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin", "/admin/games", "/admin/game-requests", "/admin/games/new"})
    void normalKullanici_403(String path) throws Exception {
        mockMvc.perform(get(path).cookie(userCookie(createActiveUser()))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin", "/admin/games", "/admin/game-requests", "/admin/games/new"})
    void admin_200(String path) throws Exception {
        mockMvc.perform(get(path).cookie(adminCookie(createAdmin()))).andExpect(status().isOk());
    }

    @Test
    void adminPaneli_istatistikleriGosterir() throws Exception {
        createPublishedGame(uniqueName("Stat"));
        createGame("draft-" + unique(), "Draft", "DRAFT");

        mockMvc.perform(get("/admin").cookie(adminCookie(createAdmin())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Administration")));
    }

    @Test
    void normalKullanici_yazmaIslemleriniYapamaz() throws Exception {
        TestUser user = createActiveUser();
        long id = createGame("g-" + unique(), "Some Game", "DRAFT");
        String requestName = uniqueName("Req");
        long requestId = createRequest(user.id(), requestName);

        mockMvc.perform(post("/admin/games").with(csrf()).cookie(userCookie(user))
                        .param("name", "Hacked Game").param("developerName", "x"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/games/" + id + "/publish").with(csrf()).cookie(userCookie(user)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/games/" + id + "/patches").with(csrf()).cookie(userCookie(user))
                        .param("version", "1").param("releasedAt", "2025-01-01"))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/admin/games/" + id + "/cover")
                        .file(new MockMultipartFile("file", "a.png", "image/png", pngBytes()))
                        .with(csrf()).cookie(userCookie(user)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/game-requests/" + requestId + "/reject").with(csrf()).cookie(userCookie(user)))
                .andExpect(status().isForbidden());

        assertThat(count("select count(*) from games where name = 'Hacked Game'")).isZero();
        assertThat(count("select count(*) from games where id = ? and status = 'DRAFT'", id)).isEqualTo(1);
        assertThat(count("select count(*) from game_patches where game_id = ?", id)).isZero();
        assertThat(count("select count(*) from media")).isZero();
        assertThat(count("select count(*) from game_requests where id = ? and status = 'PENDING'", requestId))
                .isEqualTo(1);
    }

    @Test
    void adminCerezindeRolYoksaDbdeAdminOlsaBile_jwtRolleriBelirler() throws Exception {
        // authorities come from the access token: a USER token must not reach /admin
        TestUser user = createActiveUser();
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where name = 'ADMIN'", user.id());

        mockMvc.perform(get("/admin").cookie(userCookie(user))).andExpect(status().isForbidden());
    }

    @Test
    void adminYazmaIslemi_csrfOlmadan403() throws Exception {
        mockMvc.perform(post("/admin/games").cookie(adminCookie(createAdmin()))
                        .param("name", "No Csrf Game").param("developerName", "x"))
                .andExpect(status().isForbidden());

        assertThat(count("select count(*) from games")).isZero();
    }
}

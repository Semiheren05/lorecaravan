package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Admin: user list and role assignment (the trusted wiki editors). */
class AdminUserFlowTests extends WikiIntegrationTestBase {

    private TestUser admin;
    private Cookie adminCookie;
    private TestUser target;

    @BeforeEach
    void setUp() {
        admin = createActiveUser();
        adminCookie = adminCookie(admin);
        target = createActiveUser();
    }

    private MockHttpServletRequestBuilder changeRole(long userId, String role, String action, Cookie cookie) {
        return postAs("/admin/users/" + userId + "/roles", cookie).param("role", role).param("action", action);
    }

    private List<String> rolesOf(TestUser user) {
        return jdbc.queryForList("select r.name from user_roles ur join roles r on r.id = ur.role_id "
                + "where ur.user_id = ? order by r.name", String.class, user.id());
    }

    private Cookie freshLoginCookie(TestUser user) throws Exception {
        return new Cookie(ACCESS, cookieValue(login(user.email(), PASSWORD), ACCESS));
    }

    // ---- access

    @Test
    void kullaniciListesi_yalnizAdmin() throws Exception {
        mockMvc.perform(get("/admin/users")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("/login*"));
        mockMvc.perform(get("/admin/users").cookie(userCookie(target))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users").cookie(editorCookie(target))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users").cookie(moderatorCookie(target))).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users").cookie(adminCookie)).andExpect(status().isOk());
    }

    @Test
    void rolDegistirme_adminDisindakilereKapali() throws Exception {
        TestUser victim = createActiveUser();

        mockMvc.perform(changeRole(victim.id(), "EDITOR", "grant", userCookie(target)))
                .andExpect(status().isForbidden());
        mockMvc.perform(changeRole(victim.id(), "EDITOR", "grant", moderatorCookie(target)))
                .andExpect(status().isForbidden());
        mockMvc.perform(changeRole(victim.id(), "EDITOR", "grant", null)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(rolesOf(victim)).containsExactly("USER");
    }

    @Test
    void rolDegistirme_csrfTokenSiz403() throws Exception {
        mockMvc.perform(post("/admin/users/" + target.id() + "/roles").cookie(adminCookie)
                .param("role", "EDITOR").param("action", "grant")).andExpect(status().isForbidden());

        assertThat(rolesOf(target)).containsExactly("USER");
    }

    // ---- list and search

    private String adminSearch(String q) throws Exception {
        return mockMvc.perform(get("/admin/users").param("q", q).cookie(adminCookie)).andReturn().getResponse()
                .getContentAsString();
    }

    @Test
    void liste_kullaniciAdiVeEpostayaGoreAramaYapar() throws Exception {
        TestUser third = createActiveUser();
        String byName = getBody("/admin/users?q=" + target.username(), adminCookie);
        String byMail = getBody("/admin/users?q=" + target.email(), adminCookie);
        String upper = getBody("/admin/users?q=" + target.username().toUpperCase(), adminCookie);

        for (String body : new String[] {byName, byMail, upper}) {
            assertThat(body).contains(target.username());
        }
        assertThat(byName).doesNotContain(third.username());
    }

    @Test
    void liste_bulunamayanSorgu_bosMesaj() throws Exception {
        assertThat(getBody("/admin/users?q=zz-no-such-user-" + unique(), adminCookie)).contains("No users found.");
    }

    @Test
    void arama_yuzdeVeAltCizgi_literalAranir() throws Exception {
        assertThat(adminSearch("%")).contains("No users found.");
        assertThat(adminSearch("%" + target.username().substring(1))).contains("No users found.");
        String suffix = unique();
        jdbc.update("insert into users (username, email, password_hash, email_verified, status) values (?, ?, ?, true, 'ACTIVE')",
                "us_er" + suffix, "a" + suffix + "@example.test", "x");
        jdbc.update("insert into users (username, email, password_hash, email_verified, status) values (?, ?, ?, true, 'ACTIVE')",
                "usxer" + suffix, "b" + suffix + "@example.test", "x");

        String body = adminSearch("us_er" + suffix);

        assertThat(body).contains("us_er" + suffix).doesNotContain("usxer" + suffix);
    }

    @Test
    void arama_nulKarakteri_500Vermez() throws Exception {
        // the NUL filter answers 400 before the request reaches the controller
        mockMvc.perform(get("/admin/users").param("q", "a\u0000b").cookie(adminCookie))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(java.net.URI.create("/admin/users?q=a%00b")).cookie(adminCookie)).andExpect(status().isBadRequest());
    }

    @Test
    void liste_kendiSatirindaRolDugmesiYok_digerlerindeVar() throws Exception {
        String own = getBody("/admin/users?q=" + admin.username(), adminCookie);
        String other = getBody("/admin/users?q=" + target.username(), adminCookie);

        assertThat(own).contains("You cannot change your own roles.").doesNotContain("/roles");
        assertThat(other).contains("/admin/users/" + target.id() + "/roles").contains("EDITOR");
    }

    @Test
    void liste_sacmaSayfaVeUzunSorgu_500Vermez() throws Exception {
        mockMvc.perform(get("/admin/users?page=abc").cookie(adminCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users?page=99999").cookie(adminCookie)).andExpect(status().isOk());
        mockMvc.perform(get("/admin/users?q=" + "x".repeat(500)).cookie(adminCookie)).andExpect(status().isOk());
    }

    @Test
    void liste_sorguSayfadaKacirilir() throws Exception {
        assertThat(getBody("/admin/users?q=%22%3E%3Cscript%3Ealert(1)%3C/script%3E", adminCookie))
                .doesNotContain("<script>alert(1)");
    }

    // ---- roles

    @ParameterizedTest
    @ValueSource(strings = {"EDITOR", "MODERATOR", "DEVELOPER"})
    void rolVer_sonraAl(String role) throws Exception {
        mockMvc.perform(changeRole(target.id(), role, "grant", adminCookie)).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users?saved=true"));
        assertThat(rolesOf(target)).containsExactlyInAnyOrder("USER", role);

        mockMvc.perform(changeRole(target.id(), role, "revoke", adminCookie)).andExpect(status().is3xxRedirection());
        assertThat(rolesOf(target)).containsExactly("USER");
    }

    @Test
    void rolVerme_idempotent_ikinciKezHataVermezVeTekSatirKalir() throws Exception {
        mockMvc.perform(changeRole(target.id(), "EDITOR", "grant", adminCookie)).andExpect(status().is3xxRedirection());
        mockMvc.perform(changeRole(target.id(), "EDITOR", "grant", adminCookie)).andExpect(status().is3xxRedirection());

        assertThat(rolesOf(target)).containsExactlyInAnyOrder("USER", "EDITOR");
        mockMvc.perform(changeRole(target.id(), "EDITOR", "revoke", adminCookie)).andExpect(status().is3xxRedirection());
        mockMvc.perform(changeRole(target.id(), "EDITOR", "revoke", adminCookie)).andExpect(status().is3xxRedirection());
        assertThat(rolesOf(target)).containsExactly("USER");
    }

    @Test
    void rolVerme_yonlendirmeAramaVeSayfayiKorur() throws Exception {
        mockMvc.perform(changeRole(target.id(), "EDITOR", "grant", adminCookie).param("q", "  abc  ")
                .param("page", "2")).andExpect(redirectedUrl("/admin/users?saved=true&q=abc&page=2"));
        mockMvc.perform(changeRole(target.id(), "EDITOR", "revoke", adminCookie).param("page", "abc"))
                .andExpect(redirectedUrl("/admin/users?saved=true"));
    }

    @Test
    void rolVerme_kaydedildiMesajiGorunur() throws Exception {
        assertThat(getBody("/admin/users?saved=true", adminCookie)).contains("The roles were saved.");
        assertThat(getBody("/admin/users?saved=nope", adminCookie)).doesNotContain("The roles were saved.");
    }

    @Test
    void rolVerme_sonraKullaniciYeniTokenIleEditorYetkisiKazanir() throws Exception {
        Cookie before = freshLoginCookie(target);
        mockMvc.perform(get("/wiki/queue").cookie(before)).andExpect(status().isForbidden());

        mockMvc.perform(changeRole(target.id(), "EDITOR", "grant", adminCookie)).andExpect(status().is3xxRedirection());

        Cookie after = freshLoginCookie(target);
        mockMvc.perform(get("/wiki/queue").cookie(after)).andExpect(status().isOk());
    }

    @Test
    void rolAlma_sonraYeniTokenIleYetkiKalkar() throws Exception {
        mockMvc.perform(changeRole(target.id(), "EDITOR", "grant", adminCookie));
        mockMvc.perform(get("/wiki/queue").cookie(freshLoginCookie(target))).andExpect(status().isOk());

        mockMvc.perform(changeRole(target.id(), "EDITOR", "revoke", adminCookie));

        mockMvc.perform(get("/wiki/queue").cookie(freshLoginCookie(target))).andExpect(status().isForbidden());
    }

    @Test
    void moderatorRolu_verilince_kilitlemeYetkisiGelir() throws Exception {
        Wiki wiki = createWiki();
        Page page = publishedPage(wiki, "p", "P", "x", admin.id());
        String url = wiki.pageUrl("p") + "/lock";
        mockMvc.perform(postAs(url, freshLoginCookie(target))).andExpect(status().isForbidden());

        mockMvc.perform(changeRole(target.id(), "MODERATOR", "grant", adminCookie));

        mockMvc.perform(postAs(url, freshLoginCookie(target))).andExpect(status().is3xxRedirection());
        assertThat(count("select count(*) from wiki_pages where id = ? and locked", page.id())).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "USER", "editor", "ROLE_EDITOR", "UNKNOWN", " ", "EDITOR,ADMIN"})
    void atanamazRoller_400(String role) throws Exception {
        mockMvc.perform(changeRole(target.id(), role, "grant", adminCookie)).andExpect(status().isBadRequest());
        mockMvc.perform(changeRole(target.id(), role, "revoke", adminCookie)).andExpect(status().isBadRequest());

        assertThat(rolesOf(target)).containsExactly("USER");
    }

    @Test
    void adminRolunuAlmaDenemesi_400_hedefinAdminRoluKorunur() throws Exception {
        TestUser otherAdmin = createActiveUser();
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where name = 'ADMIN'",
                otherAdmin.id());

        mockMvc.perform(changeRole(otherAdmin.id(), "ADMIN", "revoke", adminCookie)).andExpect(status().isBadRequest());

        assertThat(rolesOf(otherAdmin)).containsExactlyInAnyOrder("USER", "ADMIN");
    }

    @Test
    void bilinmeyenAction_400() throws Exception {
        mockMvc.perform(changeRole(target.id(), "EDITOR", "toggle", adminCookie)).andExpect(status().isBadRequest());
        mockMvc.perform(changeRole(target.id(), "EDITOR", "GRANT", adminCookie)).andExpect(status().isBadRequest());
        mockMvc.perform(postAs("/admin/users/" + target.id() + "/roles", adminCookie).param("role", "EDITOR"))
                .andExpect(status().isBadRequest());

        assertThat(rolesOf(target)).containsExactly("USER");
    }

    @Test
    void kendiRolunuDegistirme_403() throws Exception {
        mockMvc.perform(changeRole(admin.id(), "EDITOR", "grant", adminCookie)).andExpect(status().isForbidden());
        mockMvc.perform(changeRole(admin.id(), "MODERATOR", "revoke", adminCookie)).andExpect(status().isForbidden());

        assertThat(rolesOf(admin)).containsExactly("USER");
    }

    @Test
    void olmayanKullanici_404() throws Exception {
        mockMvc.perform(changeRole(987654321L, "EDITOR", "grant", adminCookie)).andExpect(status().isNotFound());
    }

    @Test
    void sayiOlmayanKullaniciId_hataVerir_500Degil() throws Exception {
        int status = mockMvc.perform(postAs("/admin/users/abc/roles", adminCookie).param("role", "EDITOR")
                .param("action", "grant")).andReturn().getResponse().getStatus();

        assertThat(status).isBetween(400, 499);
    }
}

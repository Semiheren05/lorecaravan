package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Admin management of character classes. */
class AdminClassFlowTests extends BuildIntegrationTestBase {

    private Mmo game;
    private Cookie admin;

    @BeforeEach
    void setUp() {
        game = createMmo();
        admin = adminCookie(createAdmin());
    }

    private String base() {
        return "/admin/games/" + game.id() + "/classes";
    }

    private long classes() {
        return count("select count(*) from game_classes where game_id = ?", game.id());
    }

    @Test
    void liste_adminGorur() throws Exception {
        mockMvc.perform(get(base()).cookie(admin)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Warrior")));
    }

    @Test
    void ekleme_slugAdanUretilirVeListelenir() throws Exception {
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Fire Mage").param("sortOrder", "5"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(base()));

        assertThat(jdbc.queryForObject("select slug from game_classes where game_id = ? and name = 'Fire Mage'",
                String.class, game.id())).isEqualTo("fire-mage");
        mockMvc.perform(get(base()).cookie(admin)).andExpect(content().string(containsString("Fire Mage")));
    }

    @Test
    void cakisanSlug_hataMesajiVeEklenmez() throws Exception {
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Another").param("slug", "warrior"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This game already has a class with this slug.")));
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Warrior"))
                .andExpect(status().isOk());

        assertThat(classes()).isEqualTo(1);
    }

    @Test
    void ayniSlugBaskaOyundaKullanilabilir() throws Exception {
        Mmo other = createMmo();

        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Mage").param("slug", "mage"));
        mockMvc.perform(post("/admin/games/" + other.id() + "/classes").with(csrf()).cookie(admin)
                .param("name", "Mage").param("slug", "mage")).andExpect(status().is3xxRedirection());

        assertThat(count("select count(*) from game_classes where slug = 'mage' and game_id in (?, ?)", game.id(),
                other.id())).isEqualTo(2);
    }

    @Test
    void gecersizForm_eklenmez() throws Exception {
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", " ")).andExpect(status().isOk());
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "x".repeat(81)))
                .andExpect(status().isOk());
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Ok").param("sortOrder", "abc"))
                .andExpect(status().isOk());
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Ok").param("sortOrder", "10001"))
                .andExpect(status().isOk());
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "!!!")).andExpect(status().isOk());

        assertThat(classes()).isEqualTo(1);
    }

    @Test
    void kullanilmayanSinif_silinir() throws Exception {
        mockMvc.perform(post(base() + "/" + game.classId() + "/delete").with(csrf()).cookie(admin))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(base()));

        assertThat(classes()).isZero();
    }

    @Test
    void kullanimdakiSinif_silinmezVeMesajGosterilir() throws Exception {
        insertBuild(game, createActiveUser().id(), "Uses class");

        mockMvc.perform(post(base() + "/" + game.classId() + "/delete").with(csrf()).cookie(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("This class is used by builds and cannot be deleted.")));

        assertThat(classes()).isEqualTo(1);
    }

    @Test
    void olmayanSinifVeBaskaOyununSinifi_404() throws Exception {
        Mmo other = createMmo();

        mockMvc.perform(post(base() + "/987654321/delete").with(csrf()).cookie(admin)).andExpect(status().isNotFound());
        mockMvc.perform(post("/admin/games/" + other.id() + "/classes/" + game.classId() + "/delete").with(csrf())
                .cookie(admin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/admin/games/987654321/classes").cookie(admin)).andExpect(status().isNotFound());

        assertThat(classes()).isEqualTo(1);
    }

    @Test
    void siradanKullanici403_anonimLogin_csrfsiz403() throws Exception {
        Cookie user = userCookie(createActiveUser());

        mockMvc.perform(get(base()).cookie(user)).andExpect(status().isForbidden());
        mockMvc.perform(post(base()).with(csrf()).cookie(user).param("name", "Hack")).andExpect(status().isForbidden());
        mockMvc.perform(post(base() + "/" + game.classId() + "/delete").with(csrf()).cookie(user))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(base())).andExpect(status().is3xxRedirection());
        mockMvc.perform(post(base()).cookie(admin).param("name", "NoCsrf")).andExpect(status().isForbidden());
        mockMvc.perform(get(base()).cookie(cookieWithRoles(createActiveUser(), "MODERATOR", "EDITOR")))
                .andExpect(status().isForbidden());

        assertThat(classes()).isEqualTo(1);
    }

    @Test
    void sinifFormdaGorunur_yenisiEklenenSinifBuildFormundaCikar() throws Exception {
        mockMvc.perform(post(base()).with(csrf()).cookie(admin).param("name", "Necromancer"));

        mockMvc.perform(get(game.buildsUrl() + "/new").cookie(userCookie(createActiveUser())))
                .andExpect(content().string(containsString("Necromancer")));
    }
}

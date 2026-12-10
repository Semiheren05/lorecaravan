package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class LoginFlowTests extends AccountIntegrationTestBase {

    private static final int ACCESS_MAX_AGE = 15 * 60;
    private static final int REFRESH_MAX_AGE = 14 * 24 * 60 * 60;

    private MockHttpServletRequestBuilder loginRequest(String identifier, String password) {
        return post("/login").with(csrf()).param("identifier", identifier).param("password", password);
    }

    private void expectSessionCookies(ResultActions result) throws Exception {
        result.andExpect(cookie().exists(ACCESS)).andExpect(cookie().exists(REFRESH))
                .andExpect(cookie().httpOnly(ACCESS, true)).andExpect(cookie().httpOnly(REFRESH, true))
                .andExpect(cookie().sameSite(ACCESS, "Lax")).andExpect(cookie().sameSite(REFRESH, "Lax"))
                .andExpect(cookie().path(ACCESS, "/")).andExpect(cookie().path(REFRESH, "/"))
                .andExpect(cookie().maxAge(ACCESS, ACCESS_MAX_AGE))
                .andExpect(cookie().maxAge(REFRESH, REFRESH_MAX_AGE))
                .andExpect(cookie().secure(ACCESS, false)).andExpect(cookie().secure(REFRESH, false));
    }

    @Test
    void epostaIleGiris_basariliOlurVeIkiCerezYazilir() throws Exception {
        TestUser user = createActiveUser();

        ResultActions result = mockMvc.perform(loginRequest(user.email(), PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        expectSessionCookies(result);

        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(1);
    }

    @Test
    void epostaBuyukHarfleYazilsaBile_girisBasarilidir() throws Exception {
        TestUser user = createActiveUser();

        expectSessionCookies(mockMvc.perform(loginRequest(user.email().toUpperCase(), PASSWORD))
                .andExpect(status().is3xxRedirection()));
    }

    @Test
    void kullaniciAdiIleGiris_basariliOlurVeIkiCerezYazilir() throws Exception {
        TestUser user = createActiveUser();

        expectSessionCookies(mockMvc.perform(loginRequest(user.username(), PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/")));
    }

    @Test
    void erisimCerezi_kullaniciKimligiTasirVeRefreshTokenSadeceHashOlarakSaklanir() throws Exception {
        TestUser user = createActiveUser();

        var result = mockMvc.perform(loginRequest(user.username(), PASSWORD)).andReturn();

        var identity = jwtService.parse(cookieValue(result, ACCESS));
        assertThat(identity).isPresent();
        assertThat(identity.get().id()).isEqualTo(user.id());
        assertThat(identity.get().username()).isEqualTo(user.username());
        assertThat(identity.get().roles()).containsExactly("USER");
        String refresh = cookieValue(result, REFRESH);
        assertThat(count("select count(*) from refresh_tokens where token_hash = ?", hash(refresh))).isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where token_hash = ?", refresh)).isZero();
    }

    @Test
    void yanlisSifreVeOlmayanKullanici_ayniGenelHatayiVerirVeCerezYazmaz() throws Exception {
        TestUser user = createActiveUser();

        var wrongPassword = mockMvc.perform(loginRequest(user.email(), "wrong-password-1"))
                .andExpect(status().isOk()).andExpect(view().name("login"))
                .andExpect(model().attribute("errorKey", "login.error.invalid"))
                .andExpect(model().attribute("offerResend", false))
                .andExpect(content().string(containsString("Invalid credentials")))
                .andExpect(cookie().doesNotExist(ACCESS)).andExpect(cookie().doesNotExist(REFRESH))
                .andReturn();
        var unknownUser = mockMvc.perform(loginRequest("ghost" + unique() + "@example.test", PASSWORD))
                .andExpect(status().isOk()).andExpect(view().name("login"))
                .andExpect(model().attribute("errorKey", "login.error.invalid"))
                .andExpect(model().attribute("offerResend", false))
                .andExpect(content().string(containsString("Invalid credentials")))
                .andExpect(cookie().doesNotExist(ACCESS)).andExpect(cookie().doesNotExist(REFRESH))
                .andReturn();

        assertThat(wrongPassword.getModelAndView().getModel().get("errorKey"))
                .isEqualTo(unknownUser.getModelAndView().getModel().get("errorKey"));
        assertThat(refreshTokenCount(user.id())).isZero();
    }

    @Test
    void olmayanKullaniciAdi_genelHataVerir() throws Exception {
        mockMvc.perform(loginRequest("ghost" + unique(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attribute("errorKey", "login.error.invalid"));
    }

    @Test
    void bosAlanlar_genelHataVerir() throws Exception {
        mockMvc.perform(loginRequest("", ""))
                .andExpect(status().isOk())
                .andExpect(model().attribute("errorKey", "login.error.invalid"))
                .andExpect(cookie().doesNotExist(ACCESS));
    }

    @Test
    void dogrulanmamisHesap_reddedilirVeYenidenGonderSeceneginiSunar() throws Exception {
        TestUser user = createUser(false, "ACTIVE");

        mockMvc.perform(loginRequest(user.email(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("errorKey", "login.error.unverified"))
                .andExpect(model().attribute("offerResend", true))
                .andExpect(cookie().doesNotExist(ACCESS)).andExpect(cookie().doesNotExist(REFRESH));

        assertThat(refreshTokenCount(user.id())).isZero();
    }

    @Test
    void bannedHesap_reddedilir() throws Exception {
        TestUser user = createUser(true, "BANNED");

        mockMvc.perform(loginRequest(user.email(), PASSWORD))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(model().attribute("errorKey", "login.error.inactive"))
                .andExpect(cookie().doesNotExist(ACCESS)).andExpect(cookie().doesNotExist(REFRESH));

        assertThat(refreshTokenCount(user.id())).isZero();
    }

    @Test
    void bannedHesapYanlisSifreyle_durumuSizdirmaz() throws Exception {
        TestUser user = createUser(true, "BANNED");

        mockMvc.perform(loginRequest(user.email(), "wrong-password-1"))
                .andExpect(model().attribute("errorKey", "login.error.invalid"));
    }

    @Test
    void suspendedHesap_reddedilir() throws Exception {
        TestUser user = createUser(true, "SUSPENDED");

        mockMvc.perform(loginRequest(user.email(), PASSWORD))
                .andExpect(model().attribute("errorKey", "login.error.inactive"))
                .andExpect(cookie().doesNotExist(ACCESS));
    }

    @Test
    void nextParametresi_guvenliYolaYonlendirir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(loginRequest(user.email(), PASSWORD).param("next", "/me?x=1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/me?x=1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"//evil.com", "https://evil.com", "/\\evil.com", "javascript:alert(1)", "evil.com",
            "//evil.com/%2e%2e"})
    void nextParametresi_aciYonlendirmeyiEngeller(String next) throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(loginRequest(user.email(), PASSWORD).param("next", next))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void basarisizGirisSonrasiGuvensizNext_formaTasinmaz() throws Exception {
        mockMvc.perform(loginRequest("ghost" + unique(), PASSWORD).param("next", "//evil.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("evil.com"))));
    }

    @Test
    void csrfOlmadanGiris_403Doner() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(post("/login").param("identifier", user.email()).param("password", PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(ACCESS));
    }
}

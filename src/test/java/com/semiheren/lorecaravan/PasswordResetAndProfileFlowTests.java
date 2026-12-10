package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Duration;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;

/** Forgot/reset password flows and the public/private profile pages. */
class PasswordResetAndProfileFlowTests extends AccountIntegrationTestBase {

    private static final String NEW_PASSWORD = "Brand-New-Passw0rd!";

    private MockHttpServletRequestBuilder resetRequest(String token, String password, String confirm) {
        return post("/reset-password").with(csrf())
                .param("token", token).param("password", password).param("passwordConfirm", confirm);
    }

    // ---- forgot password ----

    @Test
    void sifremiUnuttum_varOlanVeOlmayanEpostaIcinAyniYanitiVerir() throws Exception {
        TestUser user = createActiveUser();
        String ghost = "ghost" + unique() + "@example.test";

        var existing = mockMvc.perform(post("/forgot-password").with(csrf()).param("email", user.email()))
                .andExpect(status().isOk()).andReturn();
        var missing = mockMvc.perform(post("/forgot-password").with(csrf()).param("email", ghost))
                .andExpect(status().isOk()).andReturn();

        assertThat(existing.getModelAndView().getViewName()).isEqualTo("forgot-password")
                .isEqualTo(missing.getModelAndView().getViewName());
        assertThat(existing.getModelAndView().getModel().get("submitted")).isEqualTo(true)
                .isEqualTo(missing.getModelAndView().getModel().get("submitted"));
        assertThat(existing.getResponse().getContentAsString()).contains("we sent a password reset link");
        assertThat(missing.getResponse().getContentAsString()).contains("we sent a password reset link");

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(user.email()), anyString(), text.capture(), any());
        assertThat(text.getValue()).contains("/reset-password?token=");
        verify(mailService, never()).send(eq(ghost), anyString(), anyString(), any());
    }

    @Test
    void sifremiUnuttum_bannedHesaba_postaGondermezAmaAyniYaniti() throws Exception {
        TestUser banned = createUser(true, "BANNED");

        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", banned.email()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("submitted", true));

        verify(mailService, never()).send(eq(banned.email()), anyString(), anyString(), any());
    }

    @Test
    void sifremiUnuttum_gecersizEposta_formHatasiDoner() throws Exception {
        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", "bozuk"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "email"));
    }

    @Test
    void sifremiUnuttum_csrfOlmadan403Doner() throws Exception {
        mockMvc.perform(post("/forgot-password").param("email", "a@example.test"))
                .andExpect(status().isForbidden());
    }

    // ---- reset password ----

    @Test
    void postalaGelenTokenIleSifirlama_sifreDegisirEskiOturumlarIptalEdilirTokenTekKullanimlik() throws Exception {
        TestUser user = createActiveUser();
        loginAndGetRefreshToken(user);
        loginAndGetRefreshToken(user);
        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(2);

        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", user.email()))
                .andExpect(status().isOk());
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(user.email()), anyString(), text.capture(), any());
        String token = extractToken(text.getValue());

        mockMvc.perform(get("/reset-password").param("token", token))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password"));

        mockMvc.perform(resetRequest(token, NEW_PASSWORD, NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reset"));

        // old password no longer works, the new one does
        mockMvc.perform(post("/login").with(csrf()).param("identifier", user.email()).param("password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attribute("errorKey", "login.error.invalid"))
                .andExpect(cookie().doesNotExist(ACCESS));
        mockMvc.perform(post("/login").with(csrf()).param("identifier", user.email()).param("password", NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(cookie().exists(ACCESS)).andExpect(cookie().exists(REFRESH));
        // the two old sessions were revoked; only the one created by the new login is active
        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(1);
        assertThat(refreshTokenCount(user.id())).isEqualTo(3);

        // the token cannot be used a second time, neither to view nor to submit
        mockMvc.perform(get("/reset-password").param("token", token))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password-invalid"));
        mockMvc.perform(resetRequest(token, "Another-Passw0rd!!", "Another-Passw0rd!!"))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password-invalid"));
        mockMvc.perform(post("/login").with(csrf()).param("identifier", user.email()).param("password", NEW_PASSWORD))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void sifirlama_eskiRefreshTokenArtikOturumAcmaz() throws Exception {
        TestUser user = createActiveUser();
        String oldRefresh = loginAndGetRefreshToken(user);
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        mockMvc.perform(resetRequest(token, NEW_PASSWORD, NEW_PASSWORD)).andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, oldRefresh)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"));
    }

    @Test
    void sifirlamaSayfasi_uydurmaBosVeSuresiDolmusTokenIcinGecersizSayfayiGosterir() throws Exception {
        TestUser user = createActiveUser();
        String expired = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofSeconds(-1));

        for (String token : new String[] {"uydurma", expired}) {
            mockMvc.perform(get("/reset-password").param("token", token))
                    .andExpect(status().isOk())
                    .andExpect(view().name("reset-password-invalid"));
            mockMvc.perform(resetRequest(token, NEW_PASSWORD, NEW_PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(view().name("reset-password-invalid"));
        }
        mockMvc.perform(get("/reset-password"))
                .andExpect(view().name("reset-password-invalid"));

        mockMvc.perform(post("/login").with(csrf()).param("identifier", user.email()).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void sifirlama_dogrulamaTokeniIleYapilamaz() throws Exception {
        TestUser user = createActiveUser();
        String verificationToken = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION,
                Duration.ofHours(1));

        mockMvc.perform(resetRequest(verificationToken, NEW_PASSWORD, NEW_PASSWORD))
                .andExpect(view().name("reset-password-invalid"));
    }

    @Test
    void sifirlama_zayifVeUyusmayanSifre_formHatasiDonerVeTokenHarcanmaz() throws Exception {
        TestUser user = createActiveUser();
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        mockMvc.perform(resetRequest(token, "short", "short"))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password"))
                .andExpect(model().attributeHasFieldErrors("form", "password"));
        mockMvc.perform(resetRequest(token, NEW_PASSWORD, NEW_PASSWORD + "x"))
                .andExpect(view().name("reset-password"))
                .andExpect(model().attributeHasFieldErrors("form", "passwordConfirm"));

        mockMvc.perform(resetRequest(token, NEW_PASSWORD, NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reset"));
    }

    @Test
    void sifirlama_csrfOlmadan403Doner() throws Exception {
        TestUser user = createActiveUser();
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        mockMvc.perform(post("/reset-password")
                        .param("token", token).param("password", NEW_PASSWORD).param("passwordConfirm", NEW_PASSWORD))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/login").with(csrf()).param("identifier", user.email()).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void yeniSifirlamaTalebi_oncekiTokeniGecersizKilar() throws Exception {
        TestUser user = createActiveUser();
        String first = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));
        String second = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        mockMvc.perform(get("/reset-password").param("token", first)).andExpect(view().name("reset-password-invalid"));
        mockMvc.perform(get("/reset-password").param("token", second)).andExpect(view().name("reset-password"));
    }

    // ---- profiles ----

    @Test
    void herkeseAcikProfil_varOlanKullanici200DonerVeEpostaGorunmez() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(get("/u/" + user.username()).accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(content().string(containsString(user.username())))
                .andExpect(content().string(not(containsString(user.email()))))
                .andExpect(content().string(not(containsString("@example.test"))));
    }

    @Test
    void herkeseAcikProfil_kullaniciAdiBuyukKucukHarfDuyarsizdir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(get("/u/" + user.username().toUpperCase()).accept("text/html"))
                .andExpect(status().isOk());
    }

    @Test
    void herkeseAcikProfil_olmayanKullanici404Doner() throws Exception {
        mockMvc.perform(get("/u/yok" + unique()).accept("text/html"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/u/yok" + unique()))
                .andExpect(status().isNotFound());
    }

    @Test
    void herkeseAcikProfil_bannedKullanici404Doner() throws Exception {
        TestUser banned = createUser(true, "BANNED");

        mockMvc.perform(get("/u/" + banned.username()).accept("text/html"))
                .andExpect(status().isNotFound());
    }

    @Test
    void meSayfasi_kendiEpostasiniGosterirAmaDigerKullanicininkini_gostermez() throws Exception {
        TestUser me = createActiveUser();
        TestUser other = createActiveUser();

        mockMvc.perform(get("/me").cookie(new Cookie(ACCESS, accessTokenFor(me))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(me.email())))
                .andExpect(content().string(not(containsString(other.email()))));
    }
}

package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.account.internal.entity.TokenPurpose;

class RegistrationFlowTests extends AccountIntegrationTestBase {

    private MockHttpServletRequestBuilder registerRequest(String username, String email) {
        return post("/register").with(csrf())
                .param("username", username).param("email", email)
                .param("password", PASSWORD).param("passwordConfirm", PASSWORD)
                .param("acceptTerms", "true");
    }

    // ---- registration ----

    @Test
    void gecerliKayit_kullaniciUSERRoluylePasifOlarakOlusurVeDogrulamaPostasiGider() throws Exception {
        String suffix = unique();
        String username = "reg" + suffix;
        String email = "Reg." + suffix + "@Example.Test";

        mockMvc.perform(registerRequest(username, email))
                .andExpect(status().isOk())
                .andExpect(view().name("register-done"))
                .andExpect(model().attribute("email", email.toLowerCase()));

        Long id = jdbc.queryForObject("select id from users where username = ?", Long.class, username);
        assertThat(jdbc.queryForObject("select email from users where id = ?", String.class, id))
                .isEqualTo(email.toLowerCase());
        assertThat(jdbc.queryForObject("select email_verified from users where id = ?", Boolean.class, id)).isFalse();
        assertThat(jdbc.queryForObject("select status from users where id = ?", String.class, id))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select password_hash from users where id = ?", String.class, id))
                .isNotEqualTo(PASSWORD).startsWith("$2");
        List<String> roles = jdbc.queryForList("select r.name from user_roles ur join roles r on r.id = ur.role_id "
                + "where ur.user_id = ?", String.class, id);
        assertThat(roles).containsExactly("USER");

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(email.toLowerCase()), anyString(), text.capture(), any());
        assertThat(text.getValue()).contains("/verify-email?token=");
        // the mailed token verifies the account
        assertThat(count("select count(*) from one_time_tokens where user_id = ? and purpose = 'EMAIL_VERIFICATION' "
                + "and used_at is null", id)).isEqualTo(1);
    }

    @Test
    void gecersizAlanlar_formHatalariDonerVeKullaniciOlusmaz() throws Exception {
        String username = "a!";
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", username).param("email", "not-an-email")
                        .param("password", "short").param("passwordConfirm", "different"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "username", "email", "password", "acceptTerms"));

        assertThat(count("select count(*) from users where username = ?", username)).isZero();
    }

    @Test
    void sifreTekrariUyusmazsa_passwordConfirmHatasiDoner() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "m" + unique()).param("email", unique() + "@example.test")
                        .param("password", PASSWORD).param("passwordConfirm", PASSWORD + "x")
                        .param("acceptTerms", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "passwordConfirm"));
    }

    @Test
    void yetmisIkiBaytiAsanSifre_passwordHatasiDoner() throws Exception {
        String tooLong = "é".repeat(37);
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "m" + unique()).param("email", unique() + "@example.test")
                        .param("password", tooLong).param("passwordConfirm", tooLong)
                        .param("acceptTerms", "true"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "password"));
    }

    @Test
    void kullaniciAdiBuyukKucukHarfFarkliAmaAyniysa_cakismaHatasiDoner() throws Exception {
        TestUser existing = createActiveUser();

        mockMvc.perform(registerRequest(existing.username().toUpperCase(), unique() + "@example.test"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "username"));

        assertThat(count("select count(*) from users where lower(username) = lower(?)", existing.username()))
                .isEqualTo(1);
        // @Async runs synchronously in tests, so the (absent) mail would already have been sent
        verify(mailService, never()).send(eq(existing.email()), anyString(), anyString(), any());
    }

    @Test
    void kayitliEpostaylaKayit_basarilIKayitlaAyniYanitiVerirKullaniciOlusmazVeSahibineBilgilendirmeGider()
            throws Exception {
        TestUser existing = createActiveUser();
        String freshEmail = "fresh" + unique() + "@example.test";
        var success = mockMvc.perform(registerRequest("f" + unique(), freshEmail)).andReturn();
        long usersBefore = count("select count(*) from users");

        var attempt = mockMvc.perform(registerRequest("n" + unique(), existing.email()))
                .andExpect(status().isOk())
                .andExpect(view().name("register-done"))
                .andExpect(model().attribute("email", existing.email()))
                .andExpect(model().hasNoErrors())
                .andReturn();

        assertThat(attempt.getResponse().getStatus()).isEqualTo(success.getResponse().getStatus());
        assertThat(attempt.getModelAndView().getViewName()).isEqualTo(success.getModelAndView().getViewName());
        assertThat(count("select count(*) from users")).isEqualTo(usersBefore);
        assertThat(count("select count(*) from users where lower(email) = lower(?)", existing.email())).isEqualTo(1);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(existing.email()), anyString(), text.capture(), any());
        assertThat(text.getValue()).contains("/forgot-password").doesNotContain("/verify-email?token=");
        verify(mailService, never()).send(eq(existing.email()), anyString(),
                org.mockito.ArgumentMatchers.contains("/verify-email?token="), any());
    }

    @Test
    void kayitliEpostaBuyukHarfliVaryasyonla_ayniSekildeSessizceIslenir() throws Exception {
        TestUser existing = createUser(false, "ACTIVE");
        long usersBefore = count("select count(*) from users");

        mockMvc.perform(registerRequest("n" + unique(), existing.email().toUpperCase()))
                .andExpect(status().isOk())
                .andExpect(view().name("register-done"))
                .andExpect(model().hasNoErrors());

        assertThat(count("select count(*) from users")).isEqualTo(usersBefore);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(existing.email()), anyString(), text.capture(), any());
        assertThat(text.getValue()).contains("/forgot-password").contains("/resend-verification");
    }

    @Test
    void kullaniciAdiVeEpostaBirlikteCakisirsa_yalnizKullaniciAdiHatasiDonerVePostaGitmez() throws Exception {
        TestUser existing = createActiveUser();

        mockMvc.perform(registerRequest(existing.username(), existing.email()))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("form", "username"))
                .andExpect(result -> assertThat(((org.springframework.validation.BindingResult)
                        result.getModelAndView().getModel().get("org.springframework.validation.BindingResult.form"))
                        .getFieldErrors("email")).isEmpty());

        verify(mailService, never()).send(eq(existing.email()), anyString(), anyString(), any());
    }

    @Test
    void csrfTokenOlmadanKayit_403Doner() throws Exception {
        String username = "nocsrf" + unique();

        mockMvc.perform(post("/register")
                        .param("username", username).param("email", unique() + "@example.test")
                        .param("password", PASSWORD).param("passwordConfirm", PASSWORD)
                        .param("acceptTerms", "true"))
                .andExpect(status().isForbidden());

        assertThat(count("select count(*) from users where username = ?", username)).isZero();
    }

    // ---- e-mail verification ----

    private boolean emailVerified(TestUser user) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject("select email_verified from users where id = ?", Boolean.class, user.id()));
    }

    @Test
    void dogrulamaSayfasiGet_tokeniTuketmezSadeceOnayFormuGosterir() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(1));

        mockMvc.perform(get("/verify-email").param("token", token))
                .andExpect(status().isOk())
                .andExpect(view().name("verify-email-confirm"))
                .andExpect(content().string(containsString("Verify my email")))
                .andExpect(content().string(containsString("name=\"token\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mockMvc.perform(get("/verify-email").param("token", token)).andExpect(status().isOk());

        assertThat(emailVerified(user)).isFalse();
        assertThat(oneTimeTokens.isUsable(token, TokenPurpose.EMAIL_VERIFICATION)).isTrue();
    }

    @Test
    void gecerliDogrulamaTokeniPost_hesabiDogrular() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(1));

        mockMvc.perform(post("/verify-email").with(csrf()).param("token", token))
                .andExpect(status().isOk())
                .andExpect(view().name("verify-email"))
                .andExpect(model().attribute("verified", true));

        assertThat(emailVerified(user)).isTrue();
    }

    @Test
    void dogrulamaTokeniPostCsrfOlmadan_403DonerVeTuketilmez() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(1));

        mockMvc.perform(post("/verify-email").param("token", token)).andExpect(status().isForbidden());

        assertThat(emailVerified(user)).isFalse();
    }

    @Test
    void dogrulamaTokeniIkinciKezKullanilirsa_basarisizSayfaDoner() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(1));

        mockMvc.perform(post("/verify-email").with(csrf()).param("token", token))
                .andExpect(model().attribute("verified", true));
        mockMvc.perform(post("/verify-email").with(csrf()).param("token", token))
                .andExpect(status().isOk())
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(get("/verify-email").param("token", token))
                .andExpect(view().name("verify-email"))
                .andExpect(model().attribute("verified", false));
    }

    @Test
    void suresiDolmusDogrulamaTokeni_basarisizdirVeHesapDogrulanmaz() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofSeconds(-1));

        mockMvc.perform(post("/verify-email").with(csrf()).param("token", token))
                .andExpect(status().isOk())
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(get("/verify-email").param("token", token))
                .andExpect(view().name("verify-email"));

        assertThat(emailVerified(user)).isFalse();
    }

    @Test
    void uydurmaBosVeEksikToken_basarisizSayfaDoner() throws Exception {
        mockMvc.perform(post("/verify-email").with(csrf()).param("token", "uydurma-token"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("verified", false))
                .andExpect(content().string(containsString("invalid or has expired")));
        mockMvc.perform(post("/verify-email").with(csrf()).param("token", ""))
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(post("/verify-email").with(csrf()))
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(get("/verify-email").param("token", "uydurma-token"))
                .andExpect(view().name("verify-email"))
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(get("/verify-email"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("verified", false));
    }

    @Test
    void sifirlamaTokeniEpostaDogrulamaIcinKullanilamaz() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String token = oneTimeTokens.issue(user.id(), TokenPurpose.PASSWORD_RESET, Duration.ofHours(1));

        mockMvc.perform(post("/verify-email").with(csrf()).param("token", token))
                .andExpect(model().attribute("verified", false));
        assertThat(emailVerified(user)).isFalse();
    }

    // ---- resend verification ----

    @Test
    void dogrulamayiYenidenGonder_varOlanVeOlmayanEpostaIcinAyniYanitiVerir() throws Exception {
        TestUser unverified = createUser(false, "ACTIVE");
        String ghost = "ghost" + unique() + "@example.test";

        var existing = mockMvc.perform(post("/resend-verification").with(csrf()).param("email", unverified.email()))
                .andExpect(status().isOk()).andReturn();
        var missing = mockMvc.perform(post("/resend-verification").with(csrf()).param("email", ghost))
                .andExpect(status().isOk()).andReturn();

        assertThat(existing.getModelAndView().getViewName()).isEqualTo(missing.getModelAndView().getViewName())
                .isEqualTo("resend-verification");
        assertThat(existing.getModelAndView().getModel().get("submitted")).isEqualTo(true)
                .isEqualTo(missing.getModelAndView().getModel().get("submitted"));
        assertThat(existing.getResponse().getContentAsString()).contains("we sent a new verification link");
        assertThat(missing.getResponse().getContentAsString()).contains("we sent a new verification link");

        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(unverified.email()), anyString(), text.capture(), any());
        assertThat(text.getValue()).contains("/verify-email?token=");
        // positive sync point above (mail for the real account) proves the listener already ran
        verify(mailService, never()).send(eq(ghost), anyString(), anyString(), any());
    }

    @Test
    void dogrulamayiYenidenGonder_zatenDogrulanmisHesaba_postaGondermez() throws Exception {
        TestUser verified = createActiveUser();

        mockMvc.perform(post("/resend-verification").with(csrf()).param("email", verified.email()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("submitted", true));

        verify(mailService, never()).send(eq(verified.email()), anyString(), anyString(), any());
    }

    @Test
    void dogrulamayiYenidenGonder_gecersizEposta_formHatasiDoner() throws Exception {
        mockMvc.perform(post("/resend-verification").with(csrf()).param("email", "bozuk"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "email"));
    }

    @Test
    void dogrulamayiYenidenGonder_eskiTokenGecersizOlurYeniTokenCalisir() throws Exception {
        TestUser user = createUser(false, "ACTIVE");
        String oldToken = oneTimeTokens.issue(user.id(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(1));

        mockMvc.perform(post("/resend-verification").with(csrf()).param("email", user.email()))
                .andExpect(status().isOk());
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(user.email()), anyString(), text.capture(), any());
        String newToken = extractToken(text.getValue());

        mockMvc.perform(post("/verify-email").with(csrf()).param("token", oldToken))
                .andExpect(model().attribute("verified", false));
        mockMvc.perform(post("/verify-email").with(csrf()).param("token", newToken))
                .andExpect(model().attribute("verified", true));
        verify(mailService, never()).send(eq("nobody@example.test"), anyString(), anyString(), any());
    }
}

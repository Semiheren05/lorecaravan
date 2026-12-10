package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MvcResult;

/** Authorization rules, silent refresh with rotation and reuse detection, and logout. */
class SessionFlowTests extends AccountIntegrationTestBase {

    // ---- authorization ----

    @Test
    void anonimMe_loginSayfasinaNextIleYonlendirilir() throws Exception {
        mockMvc.perform(get("/me"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"));
    }

    @Test
    void anonimMeSorguParametresiyle_nextTamYolu_tasir() throws Exception {
        mockMvc.perform(get("/me?x=1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme%3Fx%3D1"));
    }

    @Test
    void anonimHtmxIstegi_401VeHXRedirectDoner() throws Exception {
        mockMvc.perform(get("/me").header("HX-Request", "true"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("HX-Redirect", "/login"));
    }

    @Test
    void anonimPostKorumaliAdres_csrfliIstekteLoginYonlendirmesiNextsizdir() throws Exception {
        mockMvc.perform(post("/me").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/login", "/register", "/forgot-password", "/resend-verification",
            "/reset-password", "/verify-email", "/hx/ping", "/actuator/health"})
    void herkeseAcikSayfalar_anonimErisimeAcikTir(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk());
    }

    @Test
    void gecerliErisimCerezi_meSayfasiniAcarVeKullaniciAdiGorunur() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(get("/me").cookie(new Cookie(ACCESS, accessTokenFor(user))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(user.username())))
                .andExpect(content().string(containsString(user.email())))
                .andExpect(content().string(containsString("USER")))
                // no refresh needed: no new cookies
                .andExpect(cookie().doesNotExist(ACCESS)).andExpect(cookie().doesNotExist(REFRESH));
    }

    @Test
    void girisYapmisKullanicininBasliginda_kullaniciAdiVeCikisButonuVardir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(get("/").cookie(new Cookie(ACCESS, accessTokenFor(user))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(user.username())))
                .andExpect(content().string(containsString("/logout")));
    }

    @Test
    void girisYapmisKullaniciLoginSayfasinaGidince_yonlendirilir() throws Exception {
        TestUser user = createActiveUser();

        mockMvc.perform(get("/login").param("next", "/me").cookie(new Cookie(ACCESS, accessTokenFor(user))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/me"));
    }

    @Test
    void bozukErisimCerezi_anonimSayilirVeCerezSilinir() throws Exception {
        mockMvc.perform(get("/me").cookie(new Cookie(ACCESS, "bozuk.jwt.degeri")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"))
                .andExpect(cookie().maxAge(ACCESS, 0));
    }

    @Test
    void baskaSecretIleImzalanmisErisimCerezi_reddedilir() throws Exception {
        String forged = new com.semiheren.lorecaravan.account.internal.security.JwtService(
                new com.semiheren.lorecaravan.account.internal.security.LoreSecurityProperties(
                        "some-other-secret-0123456789abcdefghijklmnop", false))
                .issue(new com.semiheren.lorecaravan.account.CurrentUser(1, "admin", java.util.Set.of("ADMIN")));

        mockMvc.perform(get("/me").cookie(new Cookie(ACCESS, forged)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"));
    }

    // ---- silent refresh ----

    @Test
    void yalnizcaRefreshCerezi_meyiAcarYeniIkiCerezVerirVeEskiTokenRevokeEdilir() throws Exception {
        TestUser user = createActiveUser();
        String oldRefresh = loginAndGetRefreshToken(user);

        MvcResult result = mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, oldRefresh)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(user.username())))
                .andExpect(cookie().exists(ACCESS)).andExpect(cookie().exists(REFRESH))
                .andExpect(cookie().httpOnly(ACCESS, true)).andExpect(cookie().httpOnly(REFRESH, true))
                .andExpect(cookie().maxAge(ACCESS, 15 * 60))
                .andExpect(cookie().maxAge(REFRESH, 14 * 24 * 60 * 60))
                .andReturn();

        String newRefresh = cookieValue(result, REFRESH);
        assertThat(newRefresh).isNotBlank().isNotEqualTo(oldRefresh);
        assertThat(jwtService.parse(cookieValue(result, ACCESS))).isPresent();
        assertThat(count("select count(*) from refresh_tokens where token_hash = ? and revoked_at is not null "
                + "and replaced_by_id is not null", hash(oldRefresh))).isEqualTo(1);
        assertThat(count("select count(*) from refresh_tokens where token_hash = ? and revoked_at is null",
                hash(newRefresh))).isEqualTo(1);
        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(1);
    }

    @Test
    void yenilenenRefreshTokenZincirdeTekrarKullanilabilir() throws Exception {
        TestUser user = createActiveUser();
        String first = loginAndGetRefreshToken(user);
        String second = cookieValue(mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, first)))
                .andExpect(status().isOk()).andReturn(), REFRESH);

        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, second)))
                .andExpect(status().isOk())
                .andExpect(cookie().exists(REFRESH));
    }

    @Test
    void suresiDolmusErisimCerezi_refreshIleSessizceYenilenir() throws Exception {
        TestUser user = createActiveUser();
        String refresh = loginAndGetRefreshToken(user);

        mockMvc.perform(get("/me").cookie(new Cookie(ACCESS, "suresi.dolmus.jwt"), new Cookie(REFRESH, refresh)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(user.username())))
                .andExpect(cookie().exists(ACCESS)).andExpect(cookie().exists(REFRESH));
    }

    @Test
    void revokeEdilmisRefreshTokenGraceDisinda_anonimOlurVeKullanicininTumTokenlariIptalEdilir() throws Exception {
        TestUser user = createActiveUser();
        String stolen = loginAndGetRefreshToken(user);
        String rotated = cookieValue(mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, stolen)))
                .andExpect(status().isOk()).andReturn(), REFRESH);
        // another active session of the same user
        loginAndGetRefreshToken(user);
        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(2);
        // age the revocation beyond the 10 second grace window
        jdbc.update("update refresh_tokens set revoked_at = revoked_at - interval '1 minute' where token_hash = ?",
                hash(stolen));

        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, stolen)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"))
                .andExpect(cookie().maxAge(REFRESH, 0)).andExpect(cookie().maxAge(ACCESS, 0));

        assertThat(unrevokedRefreshTokens(user.id())).isZero();
        // the legitimately rotated token is dead as well
        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, rotated)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void revokeEdilmisRefreshTokenGracePenceresiIcinde_istekKimlikliOlurCerezlereDokunulmazDigerTokenlarKalir()
            throws Exception {
        TestUser user = createActiveUser();
        String old = loginAndGetRefreshToken(user);
        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, old))).andExpect(status().isOk());

        // immediate replay of the same token: parallel request, not theft
        MvcResult replay = mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, old)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(user.username())))
                .andReturn();

        // the late response must not delete (or replace) the refresh cookie that the winning request set
        assertThat(replay.getResponse().getCookie(REFRESH)).isNull();
        assertThat(replay.getResponse().getHeaders("Set-Cookie"))
                .noneMatch(h -> h.startsWith(REFRESH + "="));
        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(1);
        assertThat(refreshTokenCount(user.id())).isEqualTo(2);
    }

    @Test
    void suresiDolmusRefreshToken_anonimOlurVeCerezlerSilinir() throws Exception {
        TestUser user = createActiveUser();
        String refresh = loginAndGetRefreshToken(user);
        jdbc.update("update refresh_tokens set expires_at = now() - interval '1 minute' where user_id = ?",
                user.id());

        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, refresh)))
                .andExpect(status().is3xxRedirection())
                .andExpect(cookie().maxAge(REFRESH, 0));
    }

    @Test
    void refreshSonrasiBannedOlanKullanici_yenilenemezVeTokenlariIptalEdilir() throws Exception {
        TestUser user = createActiveUser();
        String refresh = loginAndGetRefreshToken(user);
        jdbc.update("update users set status = 'BANNED' where id = ?", user.id());

        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, refresh)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"));

        assertThat(unrevokedRefreshTokens(user.id())).isZero();
    }

    @Test
    void uydurmaRefreshToken_anonimdir() throws Exception {
        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, "uydurma-refresh-token")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?next=%2Fme"));
    }

    // ---- logout ----

    @Test
    void logout_303DonerCerezleriSilerVeRefreshTokenRevokeEdilir() throws Exception {
        TestUser user = createActiveUser();
        MvcResult login = mockMvc.perform(post("/login").with(csrf())
                .param("identifier", user.email()).param("password", PASSWORD)).andReturn();
        String refresh = cookieValue(login, REFRESH);

        mockMvc.perform(post("/logout").with(csrf())
                        .cookie(new Cookie(ACCESS, cookieValue(login, ACCESS)), new Cookie(REFRESH, refresh)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"))
                .andExpect(cookie().maxAge(ACCESS, 0)).andExpect(cookie().maxAge(REFRESH, 0))
                .andExpect(cookie().httpOnly(REFRESH, true));

        assertThat(count("select count(*) from refresh_tokens where token_hash = ? and revoked_at is not null",
                hash(refresh))).isEqualTo(1);
        assertThat(unrevokedRefreshTokens(user.id())).isZero();
        // the revoked token cannot be used to get a new session
        mockMvc.perform(get("/me").cookie(new Cookie(REFRESH, refresh)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void logout_yalnizcaRefreshCerezliyken_sunucudaOturumKalmaz() throws Exception {
        // The access cookie is expired/missing, so the auth filter silently rotates first; logout must still end
        // the session (no usable refresh token may remain).
        TestUser user = createActiveUser();
        String refresh = loginAndGetRefreshToken(user);

        mockMvc.perform(post("/logout").with(csrf()).cookie(new Cookie(REFRESH, refresh)))
                .andExpect(status().isSeeOther());

        assertThat(unrevokedRefreshTokens(user.id())).isZero();
    }

    @Test
    void logout_anonimIstek_303AnasayfayaYonlendirirVeCerezleriSiler() throws Exception {
        mockMvc.perform(post("/logout").with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"))
                .andExpect(cookie().maxAge(ACCESS, 0))
                .andExpect(cookie().maxAge(REFRESH, 0));
    }

    @Test
    void logout_csrfOlmadan403Doner() throws Exception {
        TestUser user = createActiveUser();
        String refresh = loginAndGetRefreshToken(user);

        mockMvc.perform(post("/logout").cookie(new Cookie(ACCESS, accessTokenFor(user)), new Cookie(REFRESH, refresh)))
                .andExpect(status().isForbidden());

        assertThat(unrevokedRefreshTokens(user.id())).isEqualTo(1);
    }
}

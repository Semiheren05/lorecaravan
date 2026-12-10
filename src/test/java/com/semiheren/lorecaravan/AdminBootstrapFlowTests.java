package com.semiheren.lorecaravan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

import com.semiheren.lorecaravan.account.internal.service.AdminBootstrapService;
import com.semiheren.lorecaravan.account.internal.service.AdminProperties;

/**
 * Register + verify with a listed address ends with ROLE ADMIN. The admin list is swapped on the bean (not via a
 * property) so that the shared Spring context stays cached; the original value is restored afterwards.
 */
class AdminBootstrapFlowTests extends AccountIntegrationTestBase {

    @Autowired AdminBootstrapService bootstrap;

    private Object target;
    private Object originalProperties;

    @BeforeEach
    void swap() {
        target = AopProxyUtils.getSingletonTarget(bootstrap) != null ? AopProxyUtils.getSingletonTarget(bootstrap)
                : bootstrap;
        originalProperties = ReflectionTestUtils.getField(target, "properties");
    }

    @AfterEach
    void restore() {
        ReflectionTestUtils.setField(target, "properties", originalProperties);
    }

    private List<String> rolesOf(long userId) {
        return jdbc.queryForList("select r.name from user_roles ur join roles r on r.id = ur.role_id "
                + "where ur.user_id = ?", String.class, userId);
    }

    private long registerAndVerify(String email) throws Exception {
        String username = "adm" + unique();
        mockMvc.perform(post("/register").with(csrf()).param("username", username).param("email", email)
                .param("password", PASSWORD).param("passwordConfirm", PASSWORD).param("acceptTerms", "true"))
                .andExpect(status().isOk());
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailService, timeout(5000)).send(eq(email), anyString(), text.capture(), any());
        mockMvc.perform(post("/verify-email").with(csrf()).param("token", extractToken(text.getValue())))
                .andExpect(status().isOk());
        return jdbc.queryForObject("select id from users where username = ?", Long.class, username);
    }

    @Test
    void listedeOlanEmailleKayitVeDogrulama_adminRoluVerir() throws Exception {
        String email = "boot" + unique() + "@example.test";
        ReflectionTestUtils.setField(target, "properties", new AdminProperties(email));

        long id = registerAndVerify(email);

        assertThat(rolesOf(id)).containsExactlyInAnyOrder("USER", "ADMIN");
        assertThat(count("select count(*) from users where id = ? and email_verified = true", id)).isEqualTo(1);
    }

    @Test
    void listedeOlmayanEmail_adminOlmaz_ancakDogrulanir() throws Exception {
        ReflectionTestUtils.setField(target, "properties", new AdminProperties("someone.else@example.test"));
        String email = "plain" + unique() + "@example.test";

        long id = registerAndVerify(email);

        assertThat(rolesOf(id)).containsExactly("USER");
        assertThat(count("select count(*) from users where id = ? and email_verified = true", id)).isEqualTo(1);
    }
}

package com.semiheren.lorecaravan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.account.internal.security.JwtService;
import com.semiheren.lorecaravan.account.internal.security.TokenUtil;
import com.semiheren.lorecaravan.account.internal.service.OneTimeTokenService;
import com.semiheren.lorecaravan.shared.mail.MailService;

/**
 * Shared Spring context for all account integration tests (one cached context: same annotations and mock set).
 * Every test creates its own uniquely named users, so tests do not depend on each other or on table cleanup.
 */
@Import({TestcontainersConfiguration.class, SyncAsyncTestConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
abstract class AccountIntegrationTestBase {

    static final String PASSWORD = "S3cret-Passw0rd!";
    static final String ACCESS = "LC_ACCESS";
    static final String REFRESH = "LC_REFRESH";

    private static final Pattern TOKEN_IN_LINK = Pattern.compile("token=([A-Za-z0-9_-]+)");
    private static volatile String passwordHash;

    @Autowired protected MockMvc mockMvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected OneTimeTokenService oneTimeTokens;
    @Autowired protected JwtService jwtService;

    @MockitoBean protected MailService mailService;

    record TestUser(long id, String username, String email) {
    }

    protected static String unique() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    protected TestUser createUser(boolean emailVerified, String status) {
        String suffix = unique();
        String username = "u" + suffix;
        String email = "u" + suffix + "@example.test";
        Long id = jdbc.queryForObject(
                "insert into users (username, email, password_hash, email_verified, status) "
                        + "values (?, ?, ?, ?, ?) returning id",
                Long.class, username, email, hashedPassword(), emailVerified, status);
        jdbc.update("insert into user_roles (user_id, role_id) values (?, 1)", id);
        return new TestUser(id, username, email);
    }

    protected TestUser createActiveUser() {
        return createUser(true, "ACTIVE");
    }

    private String hashedPassword() {
        if (passwordHash == null) {
            passwordHash = passwordEncoder.encode(PASSWORD);
        }
        return passwordHash;
    }

    protected MvcResult login(String identifier, String password) throws Exception {
        return mockMvc.perform(post("/login").with(csrf())
                .param("identifier", identifier).param("password", password)).andReturn();
    }

    /** Logs in and returns the raw refresh token from the response cookie. */
    protected String loginAndGetRefreshToken(TestUser user) throws Exception {
        MvcResult result = mockMvc.perform(post("/login").with(csrf())
                .param("identifier", user.email()).param("password", PASSWORD))
                .andExpect(status().is3xxRedirection()).andReturn();
        return cookieValue(result, REFRESH);
    }

    protected static String cookieValue(MvcResult result, String name) {
        Cookie cookie = result.getResponse().getCookie(name);
        return cookie == null ? null : cookie.getValue();
    }

    protected static MockHttpServletRequestBuilder withCookies(MockHttpServletRequestBuilder request,
            Cookie... cookies) {
        return request.cookie(cookies);
    }

    protected String accessTokenFor(TestUser user) {
        return jwtService.issue(new com.semiheren.lorecaravan.account.CurrentUser(user.id(), user.username(),
                java.util.Set.of("USER")));
    }

    protected static String extractToken(String mailText) {
        Matcher matcher = TOKEN_IN_LINK.matcher(mailText);
        if (!matcher.find()) {
            throw new AssertionError("No token link in mail text: " + mailText);
        }
        return matcher.group(1);
    }

    protected long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    protected long unrevokedRefreshTokens(long userId) {
        return count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", userId);
    }

    protected long refreshTokenCount(long userId) {
        return count("select count(*) from refresh_tokens where user_id = ?", userId);
    }

    protected static String hash(String raw) {
        return TokenUtil.sha256Hex(raw);
    }
}

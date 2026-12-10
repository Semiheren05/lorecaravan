package com.semiheren.lorecaravan;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Set;

import javax.imageio.ImageIO;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;

import com.semiheren.lorecaravan.account.CurrentUser;

/**
 * Base of the catalog integration tests. Same Spring context as the account tests (no extra annotations or mocks).
 * The catalog tables are emptied before every test because list and pagination assertions need a known state;
 * users are never removed (every test creates its own).
 */
abstract class CatalogIntegrationTestBase extends AccountIntegrationTestBase {

    @BeforeEach
    void cleanCatalog() {
        jdbc.update("delete from game_requests");
        jdbc.update("delete from games");
        jdbc.update("delete from media");
        jdbc.update("delete from tags");
    }

    protected Cookie userCookie(TestUser user) {
        return new Cookie(ACCESS, accessTokenFor(user));
    }

    protected TestUser createAdmin() {
        return createActiveUser();
    }

    protected Cookie adminCookie(TestUser user) {
        return new Cookie(ACCESS,
                jwtService.issue(new CurrentUser(user.id(), user.username(), Set.of("USER", "ADMIN"))));
    }

    protected long createGame(String slug, String name, String status) {
        return createGame(slug, name, status, false, null);
    }

    protected long createGame(String slug, String name, String status, boolean mmorpg, LocalDate releaseDate) {
        Long id = jdbc.queryForObject(
                "insert into games (slug, name, developer_name, status, is_mmorpg, release_date, summary) "
                        + "values (?, ?, ?, ?, ?, ?, ?) returning id",
                Long.class, slug, name, "Dev " + name, status, mmorpg,
                releaseDate == null ? null : java.sql.Date.valueOf(releaseDate), "Summary of " + name);
        return id;
    }

    protected long createPublishedGame(String name) {
        return createGame(CatalogIntegrationTestBase.slug(name), name, "PUBLISHED");
    }

    protected void addGenre(long gameId, String genreSlug) {
        jdbc.update("insert into game_genres (game_id, genre_id) select ?, id from genres where slug = ?",
                gameId, genreSlug);
    }

    protected void addPlatform(long gameId, String platformSlug) {
        jdbc.update("insert into game_platforms (game_id, platform_id) select ?, id from platforms where slug = ?",
                gameId, platformSlug);
    }

    protected short genreId(String slug) {
        return jdbc.queryForObject("select id from genres where slug = ?", Short.class, slug);
    }

    protected short platformId(String slug) {
        return jdbc.queryForObject("select id from platforms where slug = ?", Short.class, slug);
    }

    protected void addPatch(long gameId, String version, LocalDate releasedAt) {
        jdbc.update("insert into game_patches (game_id, version, released_at) values (?, ?, ?)", gameId, version,
                java.sql.Date.valueOf(releasedAt));
    }

    protected long createRequest(long requesterId, String name) {
        return jdbc.queryForObject("insert into game_requests (requester_id, name) values (?, ?) returning id",
                Long.class, requesterId, name);
    }

    protected static String slug(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    }

    protected static String uniqueName(String prefix) {
        return prefix + unique();
    }

    protected static byte[] pngBytes() {
        return imageBytes("png");
    }

    protected static byte[] jpegBytes() {
        return imageBytes("jpg");
    }

    private static byte[] imageBytes(String format) {
        try {
            BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    protected static String body(org.springframework.test.web.servlet.MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }
}

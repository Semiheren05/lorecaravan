package com.semiheren.lorecaravan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;

import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.semiheren.lorecaravan.account.CurrentUser;

/**
 * Base of the build, recipe and engagement integration tests. Same Spring context as the other integration tests
 * (no extra annotations or mocks). Every test starts with empty catalog tables (builds, recipes and classes go
 * away with the games); users are never removed.
 */
abstract class BuildIntegrationTestBase extends CatalogIntegrationTestBase {

    /** A published MMORPG with one class and one patch ("1.0"). */
    record Mmo(long id, String slug, String name, long classId, long patchId) {
        String buildsUrl() {
            return "/games/" + slug + "/builds";
        }

        String recipesUrl() {
            return "/games/" + slug + "/recipes";
        }
    }

    private static final Pattern CONTENT_ID = Pattern.compile("/(?:builds|recipes)/(\\d+)-");

    protected Cookie cookieWithRoles(TestUser user, String... roles) {
        Set<String> all = new java.util.HashSet<>(Set.of("USER"));
        all.addAll(Set.of(roles));
        return new Cookie(ACCESS, jwtService.issue(new CurrentUser(user.id(), user.username(), all)));
    }

    protected Mmo createMmo() {
        String name = uniqueName("Mmo");
        long id = createGame(slug(name), name, "PUBLISHED", true, null);
        long classId = createClass(id, "warrior", "Warrior");
        long patchId = createPatch(id, "1.0", LocalDate.of(2025, 1, 1));
        return new Mmo(id, slug(name), name, classId, patchId);
    }

    protected long createClass(long gameId, String slug, String name) {
        return jdbc.queryForObject(
                "insert into game_classes (game_id, slug, name) values (?, ?, ?) returning id", Long.class,
                gameId, slug, name);
    }

    protected long createPatch(long gameId, String version, LocalDate releasedAt) {
        return jdbc.queryForObject(
                "insert into game_patches (game_id, version, released_at) values (?, ?, ?) returning id",
                Long.class, gameId, version, java.sql.Date.valueOf(releasedAt));
    }

    protected long insertBuild(Mmo game, Long authorId, String title) {
        return insertBuild(game, authorId, title, game.classId(), game.patchId(), "PVE", 0, "PUBLISHED", "0 seconds");
    }

    protected long insertBuild(Mmo game, Long authorId, String title, long classId, long patchId, String playstyle,
            int score, String status, String age) {
        return jdbc.queryForObject(
                "insert into builds (game_id, author_id, patch_id, class_id, title, slug, playstyle, score, status, "
                        + "created_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?, now() - cast(? as interval)) returning id",
                Long.class, game.id(), authorId, patchId, classId, title, slug(title), playstyle, score, status, age);
    }

    protected long insertRecipe(Mmo game, Long authorId, String itemName, String profession, long patchId,
            String status) {
        return jdbc.queryForObject(
                "insert into recipes (game_id, author_id, patch_id, item_name, slug, profession, status) "
                        + "values (?, ?, ?, ?, ?, ?, ?) returning id",
                Long.class, game.id(), authorId, patchId, itemName, slug(itemName), profession, status);
    }

    protected String buildUrl(Mmo game, long id, String title) {
        return game.buildsUrl() + "/" + id + "-" + slug(title);
    }

    protected String recipeUrl(Mmo game, long id, String itemName) {
        return game.recipesUrl() + "/" + id + "-" + slug(itemName);
    }

    protected long scoreOf(long buildId) {
        return count("select score from builds where id = ?", buildId);
    }

    protected long reputationOf(TestUser user) {
        return count("select reputation from users where id = ?", user.id());
    }

    protected static long idFromLocation(MvcResult result) {
        String location = result.getResponse().getHeader("Location");
        if (location == null) {
            throw new AssertionError("No Location header, status " + result.getResponse().getStatus());
        }
        Matcher matcher = CONTENT_ID.matcher(location);
        if (!matcher.find()) {
            throw new AssertionError("No content id in Location: " + location);
        }
        return Long.parseLong(matcher.group(1));
    }

    /** POST of the build form with a valid set of fields; callers may add or override nothing (use the overload). */
    protected MockHttpServletRequestBuilder buildForm(String url, Cookie cookie, Mmo game, String title) {
        return buildForm(url, cookie, title, String.valueOf(game.classId()), String.valueOf(game.patchId()));
    }

    protected MockHttpServletRequestBuilder buildForm(String url, Cookie cookie, String title, String classId,
            String patchId) {
        MockHttpServletRequestBuilder request = post(url).with(csrf()).param("title", title)
                .param("classId", classId).param("patchId", patchId).param("playstyle", "PVE")
                .param("summary", "A summary").param("descriptionMd", "Plain **bold** text");
        return cookie == null ? request : request.cookie(cookie);
    }

    protected MockHttpServletRequestBuilder recipeForm(String url, Cookie cookie, String itemName, String patchId) {
        MockHttpServletRequestBuilder request = post(url).with(csrf()).param("itemName", itemName)
                .param("profession", "Alchemy").param("requiredLevel", "10").param("patchId", patchId)
                .param("stepsMd", "Mix **well**").param("ingName", "Herb", "Water").param("ingQty", "2", "1");
        return cookie == null ? request : request.cookie(cookie);
    }
}

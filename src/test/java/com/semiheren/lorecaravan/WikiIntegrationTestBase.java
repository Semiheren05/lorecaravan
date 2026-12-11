package com.semiheren.lorecaravan;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;

import jakarta.servlet.http.Cookie;

import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Base of the wiki integration tests. Same Spring context as the other integration tests (no extra annotations or
 * mocks). The catalog tables are emptied before every test (wiki pages go away with their games); users are never
 * removed.
 */
abstract class WikiIntegrationTestBase extends BuildIntegrationTestBase {

    /** A published game with a wiki. */
    record Wiki(long gameId, String slug, String name) {
        String url() {
            return "/games/" + slug + "/wiki";
        }

        String pageUrl(String pageSlug) {
            return url() + "/" + pageSlug;
        }
    }

    /** A page with its first (approved) revision. */
    record Page(long id, String slug, long revisionId) {
    }

    protected Wiki createWiki() {
        String name = uniqueName("Wikigame");
        long id = createGame(slug(name), name, "PUBLISHED");
        return new Wiki(id, slug(name), name);
    }

    protected long insertPage(Wiki wiki, String slug, String title, String status, boolean locked) {
        return jdbc.queryForObject(
                "insert into wiki_pages (game_id, slug, title, status, locked) values (?, ?, ?, ?, ?) returning id",
                Long.class, wiki.gameId(), slug, title, status, locked);
    }

    protected long insertRevision(long pageId, Long authorId, Long baseId, String title, String content,
            String status) {
        return jdbc.queryForObject(
                "insert into wiki_revisions (page_id, author_id, base_revision_id, title, content_md, status, "
                        + "reviewed_at) values (?, ?, ?, ?, ?, ?, case when ? = 'PENDING' then null else now() end) "
                        + "returning id",
                Long.class, pageId, authorId, baseId, title, content, status, status);
    }

    protected void setCurrent(long pageId, long revisionId) {
        jdbc.update("update wiki_pages set current_revision_id = ? where id = ?", revisionId, pageId);
    }

    /** A published page whose current revision is approved. */
    protected Page publishedPage(Wiki wiki, String slug, String title, String content, Long authorId) {
        long pageId = insertPage(wiki, slug, title, "PUBLISHED", false);
        long revisionId = insertRevision(pageId, authorId, null, title, content, "APPROVED");
        setCurrent(pageId, revisionId);
        return new Page(pageId, slug, revisionId);
    }

    /** An additional approved revision that becomes the current one. */
    protected long approvedRevision(Page page, Long authorId, String title, String content) {
        long id = insertRevision(page.id(), authorId, null, title, content, "APPROVED");
        setCurrent(page.id(), id);
        return id;
    }

    protected long pendingRevision(Page page, Long authorId, Long baseId, String title, String content) {
        return insertRevision(page.id(), authorId, baseId, title, content, "PENDING");
    }

    /** A page that waits for review together with its first revision. */
    protected Page pendingPage(Wiki wiki, String slug, String title, String content, Long authorId) {
        long pageId = insertPage(wiki, slug, title, "PENDING", false);
        long revisionId = insertRevision(pageId, authorId, null, title, content, "PENDING");
        return new Page(pageId, slug, revisionId);
    }

    protected String pageStatus(long pageId) {
        return jdbc.queryForObject("select status from wiki_pages where id = ?", String.class, pageId);
    }

    /** The version of a revision (0 when the revision does not exist). */
    protected int versionOf(long revisionId) {
        return jdbc.queryForList("select version from wiki_revisions where id = ?", Integer.class, revisionId)
                .stream().findFirst().orElse(0);
    }

    protected String revisionStatus(long revisionId) {
        return jdbc.queryForObject("select status from wiki_revisions where id = ?", String.class, revisionId);
    }

    protected Long currentRevisionOf(long pageId) {
        return jdbc.queryForObject("select current_revision_id from wiki_pages where id = ?", Long.class, pageId);
    }

    protected long revisionCount(long pageId) {
        return count("select count(*) from wiki_revisions where page_id = ?", pageId);
    }

    protected long pendingCount(long pageId, TestUser author) {
        return count("select count(*) from wiki_revisions where page_id = ? and author_id = ? and status = 'PENDING'",
                pageId, author.id());
    }

    protected long pageCount(Wiki wiki) {
        return count("select count(*) from wiki_pages where game_id = ?", wiki.gameId());
    }

    protected List<String> categorySlugs(long pageId) {
        return jdbc.queryForList("select category_slug from wiki_page_categories where page_id = ? order by 1",
                String.class, pageId);
    }

    protected Cookie editorCookie(TestUser user) {
        return cookieWithRoles(user, "EDITOR");
    }

    protected Cookie moderatorCookie(TestUser user) {
        return cookieWithRoles(user, "MODERATOR");
    }

    protected Cookie adminRoleCookie(TestUser user) {
        return cookieWithRoles(user, "ADMIN");
    }

    protected MockHttpServletRequestBuilder withCookie(MockHttpServletRequestBuilder request, Cookie cookie) {
        return cookie == null ? request : request.cookie(cookie);
    }

    /** POST of the wiki form with the license box ticked. */
    protected MockHttpServletRequestBuilder wikiForm(String url, Cookie cookie, String title, String content) {
        return withCookie(post(url).with(csrf()).param("title", title).param("contentMd", content)
                .param("licenseAccepted", "true"), cookie);
    }

    protected MockHttpServletRequestBuilder postAs(String url, Cookie cookie) {
        return withCookie(post(url).with(csrf()), cookie);
    }

    protected String getBody(String url, Cookie cookie) throws Exception {
        MvcResult result = mockMvc.perform(withCookie(get(url), cookie)).andReturn();
        return result.getResponse().getContentAsString();
    }

    protected int getStatus(String url, Cookie cookie) throws Exception {
        return mockMvc.perform(withCookie(get(url), cookie)).andReturn().getResponse().getStatus();
    }
}

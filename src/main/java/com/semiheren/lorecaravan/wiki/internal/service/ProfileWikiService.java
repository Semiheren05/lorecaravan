package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.wiki.WikiApi;
import com.semiheren.lorecaravan.wiki.internal.dto.ProfileWikiItem;
import com.semiheren.lorecaravan.wiki.internal.dto.ProfileWikiResponse;

/** Wiki contributions shown on a public profile (loaded by HTMX from the profile page). */
@Service
public class ProfileWikiService {

    private static final int RECENT = 10;

    private final AccountApi accountApi;
    private final WikiApi wikiApi;

    public ProfileWikiService(AccountApi accountApi, WikiApi wikiApi) {
        this.accountApi = accountApi;
        this.wikiApi = wikiApi;
    }

    @Transactional(readOnly = true)
    public ProfileWikiResponse forUser(String username) {
        CurrentUser user = accountApi.findActiveUserByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));
        List<ProfileWikiItem> items = wikiApi.recentByAuthor(user.id(), RECENT).stream()
                .map(page -> new ProfileWikiItem(page.title(), page.url(), page.gameName(), page.updatedAt()))
                .toList();
        return new ProfileWikiResponse(user.username(), wikiApi.countApprovedByAuthor(user.id()), items);
    }
}

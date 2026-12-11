package com.semiheren.lorecaravan.build.internal.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.account.CurrentUser;
import com.semiheren.lorecaravan.build.BuildApi;
import com.semiheren.lorecaravan.build.BuildSummary;
import com.semiheren.lorecaravan.build.internal.dto.ProfileBuildItem;
import com.semiheren.lorecaravan.build.internal.dto.ProfileBuildsResponse;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Build contributions shown on a public profile (loaded by HTMX from the profile page). */
@Service
public class ProfileBuildsService {

    private static final int RECENT = 10;

    private final AccountApi accountApi;
    private final BuildApi buildApi;

    public ProfileBuildsService(AccountApi accountApi, BuildApi buildApi) {
        this.accountApi = accountApi;
        this.buildApi = buildApi;
    }

    @Transactional(readOnly = true)
    public ProfileBuildsResponse forUser(String username) {
        CurrentUser user = accountApi.findActiveUserByUsername(username)
                .orElseThrow(() -> new NotFoundException("User not found"));
        List<ProfileBuildItem> items = buildApi.recentByAuthor(user.id(), RECENT).stream()
                .map(b -> new ProfileBuildItem(b.title(), b.url(), b.gameName(), b.className(), b.score(),
                        b.createdAt())).toList();
        return new ProfileBuildsResponse(user.username(), buildApi.countByAuthor(user.id()), items);
    }
}

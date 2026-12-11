package com.semiheren.lorecaravan.build.internal.service;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.build.internal.repository.BuildRepository;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetResolver;
import com.semiheren.lorecaravan.engagement.TargetType;

/** Lets the engagement module vote on, comment on and save builds. Visible = published build of a published game. */
@Component
public class BuildTargetResolver implements TargetResolver {

    private final BuildRepository buildRepository;
    private final ContentResolverSupport support;

    BuildTargetResolver(BuildRepository buildRepository, ContentResolverSupport support) {
        this.buildRepository = buildRepository;
        this.support = support;
    }

    @Override
    public boolean supports(TargetType type) {
        return type == TargetType.BUILD;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TargetInfo> resolve(long id) {
        return Optional.ofNullable(resolveAll(java.util.List.of(id)).get(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, TargetInfo> resolveAll(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return support.toInfos(TargetType.BUILD, buildRepository.findLinks(ids));
    }
}

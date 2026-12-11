package com.semiheren.lorecaravan.build.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.build.internal.repository.RecipeRepository;
import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetResolver;
import com.semiheren.lorecaravan.engagement.TargetType;

/** Lets the engagement module vote on, comment on and save recipes. */
@Component
public class RecipeTargetResolver implements TargetResolver {

    private final RecipeRepository recipeRepository;
    private final ContentResolverSupport support;

    RecipeTargetResolver(RecipeRepository recipeRepository, ContentResolverSupport support) {
        this.recipeRepository = recipeRepository;
        this.support = support;
    }

    @Override
    public boolean supports(TargetType type) {
        return type == TargetType.RECIPE;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TargetInfo> resolve(long id) {
        return Optional.ofNullable(resolveAll(List.of(id)).get(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, TargetInfo> resolveAll(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return support.toInfos(TargetType.RECIPE, recipeRepository.findLinks(ids));
    }
}

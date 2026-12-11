package com.semiheren.lorecaravan.engagement.internal.service;

import java.util.List;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.engagement.TargetInfo;
import com.semiheren.lorecaravan.engagement.TargetResolver;
import com.semiheren.lorecaravan.engagement.TargetType;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Finds the {@link TargetResolver} of a content type (resolvers are beans of the content modules). */
@Component
public class TargetRegistry {

    private final List<TargetResolver> resolvers;

    public TargetRegistry(List<TargetResolver> resolvers) {
        this.resolvers = resolvers;
    }

    public TargetResolver resolverFor(TargetType type) {
        return resolvers.stream().filter(r -> r.supports(type)).findFirst()
                .orElseThrow(() -> new NotFoundException("Unknown content type"));
    }

    /** The content if it exists and is visible; otherwise a 404. */
    public TargetInfo requireVisible(TargetType type, long id) {
        return resolverFor(type).resolve(id).filter(TargetInfo::visible)
                .orElseThrow(() -> new NotFoundException("Content not found"));
    }
}

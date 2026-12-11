package com.semiheren.lorecaravan.engagement;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Implemented as a bean by the module that owns a content type. */
public interface TargetResolver {

    boolean supports(TargetType type);

    /** The content, or empty when it does not exist. Hidden content is returned with {@code visible=false}. */
    Optional<TargetInfo> resolve(long id);

    /** Batch variant for lists (one query); unknown ids are absent from the result. */
    Map<Long, TargetInfo> resolveAll(Collection<Long> ids);
}

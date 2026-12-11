package com.semiheren.lorecaravan.engagement.internal.entity;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import com.semiheren.lorecaravan.engagement.TargetType;

@Embeddable
public record FavoriteId(@Column(name = "user_id") Long userId,
        @Enumerated(EnumType.STRING) @Column(name = "target_type") TargetType targetType,
        @Column(name = "target_id") Long targetId) implements Serializable {
}

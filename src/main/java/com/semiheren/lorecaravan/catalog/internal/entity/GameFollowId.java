package com.semiheren.lorecaravan.catalog.internal.entity;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record GameFollowId(@Column(name = "user_id") Long userId, @Column(name = "game_id") Long gameId)
        implements Serializable {
}

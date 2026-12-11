package com.semiheren.lorecaravan.build.internal.entity;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A crafting recipe. Like {@link Build}, the score changes only through an atomic update query. */
@Entity
@Table(name = "recipes")
public class Recipe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "game_id", nullable = false, updatable = false)
    private Long gameId;

    @Column(name = "author_id")
    private Long authorId;

    @Column(name = "patch_id", nullable = false)
    private Long patchId;

    @Column(name = "item_name", nullable = false, length = 120)
    private String itemName;

    @Column(nullable = false, length = 140)
    private String slug;

    @Column(nullable = false, length = 60)
    private String profession;

    @Column(name = "required_level")
    private Integer requiredLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<Ingredient> ingredients = List.of();

    @Column(name = "steps_md", nullable = false, columnDefinition = "text")
    private String stepsMd = "";

    @Column(nullable = false, insertable = false, updatable = false)
    private int score;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ContentStatus status = ContentStatus.PUBLISHED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Recipe() {
    }

    public Recipe(Long gameId, Long authorId) {
        this.gameId = gameId;
        this.authorId = authorId;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void update(Long patchId, String itemName, String slug, String profession, Integer requiredLevel,
            List<Ingredient> ingredients, String stepsMd) {
        this.patchId = patchId;
        this.itemName = itemName;
        this.slug = slug;
        this.profession = profession;
        this.requiredLevel = requiredLevel;
        this.ingredients = List.copyOf(ingredients);
        this.stepsMd = stepsMd;
    }

    public void delete() {
        this.status = ContentStatus.DELETED;
    }

    public Long getId() { return id; }
    public Long getGameId() { return gameId; }
    public Long getAuthorId() { return authorId; }
    public Long getPatchId() { return patchId; }
    public String getItemName() { return itemName; }
    public String getSlug() { return slug; }
    public String getProfession() { return profession; }
    public Integer getRequiredLevel() { return requiredLevel; }
    public List<Ingredient> getIngredients() { return ingredients; }
    public String getStepsMd() { return stepsMd; }
    public int getScore() { return score; }
    public ContentStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}

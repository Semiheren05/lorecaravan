package com.semiheren.lorecaravan.account.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "roles")
public class Role {

    public static final String USER = "USER";

    @Id
    private Short id;

    @Column(nullable = false, length = 32)
    private String name;

    protected Role() {
    }

    public Short getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}

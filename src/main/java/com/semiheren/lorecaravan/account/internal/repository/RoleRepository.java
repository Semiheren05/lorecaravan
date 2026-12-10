package com.semiheren.lorecaravan.account.internal.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.semiheren.lorecaravan.account.internal.entity.Role;

public interface RoleRepository extends JpaRepository<Role, Short> {

    Optional<Role> findByName(String name);
}

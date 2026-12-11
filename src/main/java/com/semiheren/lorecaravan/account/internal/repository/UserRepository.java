package com.semiheren.lorecaravan.account.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.semiheren.lorecaravan.account.internal.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    @Query("select count(u) > 0 from User u where lower(u.username) = lower(:username)")
    boolean existsByUsername(@Param("username") String username);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    /** Roles are fetched in the same query (no N+1 when building the principal). */
    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where u.id = :id")
    Optional<User> findWithRolesById(@Param("id") Long id);

    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findWithRolesByEmail(@Param("email") String email);

    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where lower(u.username) = lower(:username)")
    Optional<User> findWithRolesByUsername(@Param("username") String username);

    @Query("select u from User u where lower(u.username) = lower(:username)")
    Optional<User> findByUsername(@Param("username") String username);

    /** Atomic increment (no read-modify-write race between concurrent votes). */
    @Modifying
    @Query("update User u set u.reputation = u.reputation + :delta where u.id = :id")
    int addReputation(@Param("id") Long id, @Param("delta") int delta);

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmail(@Param("email") String email);

    /** Ids of the users whose name or email contains the pattern (escape character '!'), by name. */
    @Query("select u.id from User u where lower(u.username) like :pattern escape '!' "
            + "or lower(u.email) like :pattern escape '!' order by lower(u.username), u.id")
    List<Long> searchIds(@Param("pattern") String pattern, Pageable pageable);

    @Query("select count(u) from User u where lower(u.username) like :pattern escape '!' "
            + "or lower(u.email) like :pattern escape '!'")
    long countSearch(@Param("pattern") String pattern);

    /** Users with their roles in one query (no N+1 for the admin list). */
    @EntityGraph(attributePaths = "roles")
    @Query("select u from User u where u.id in :ids")
    List<User> findWithRolesByIdIn(@Param("ids") Collection<Long> ids);
}

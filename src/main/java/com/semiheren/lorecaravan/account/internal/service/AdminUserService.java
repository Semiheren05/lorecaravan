package com.semiheren.lorecaravan.account.internal.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.internal.dto.AdminUserList;
import com.semiheren.lorecaravan.account.internal.dto.AdminUserRow;
import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;
import com.semiheren.lorecaravan.shared.text.SearchText;
import com.semiheren.lorecaravan.shared.error.BadRequestException;
import com.semiheren.lorecaravan.shared.error.ForbiddenException;
import com.semiheren.lorecaravan.shared.error.NotFoundException;
import com.semiheren.lorecaravan.shared.web.PageParams;

/**
 * Admin user list and role assignment (for example the trusted wiki editors). Callers must be authorized
 * (ROLE_ADMIN). The ADMIN and USER roles are never changed here and nobody changes their own roles. A changed role
 * reaches the user's access token when it is renewed (within 15 minutes).
 */
@Service
public class AdminUserService {

    public static final int PAGE_SIZE = 25;

    /** Roles an admin may grant and revoke. */
    public static final List<String> ASSIGNABLE_ROLES = List.of("EDITOR", "MODERATOR", "DEVELOPER");

    private static final int MAX_QUERY = 100;
    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    public AdminUserService(UserRepository userRepository, RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
    }

    @Transactional(readOnly = true)
    public AdminUserList search(String rawQuery, String rawPage, long adminId) {
        String query = SearchText.clean(rawQuery, MAX_QUERY);
        String pattern = SearchText.likePattern(query);
        int page = PageParams.page(rawPage);
        long total = userRepository.countSearch(pattern);
        List<Long> ids = userRepository.searchIds(pattern, PageRequest.of(page, PAGE_SIZE));
        Map<Long, User> users = ids.isEmpty() ? Map.of()
                : userRepository.findWithRolesByIdIn(ids).stream()
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        List<AdminUserRow> rows = ids.stream().map(users::get).filter(java.util.Objects::nonNull)
                .map(user -> new AdminUserRow(user.getId(), user.getUsername(), user.getEmail(),
                        user.getReputation(), user.getStatus().name(),
                        user.getRoles().stream().map(Role::getName).sorted(Comparator.naturalOrder()).toList(),
                        user.getCreatedAt(), user.getId() == adminId))
                .toList();
        return new AdminUserList(rows, page, (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE), total, query);
    }

    /** Grants or revokes one assignable role; doing it twice changes nothing. */
    @Transactional
    public void changeRole(long adminId, long userId, String roleName, boolean grant) {
        if (roleName == null || !ASSIGNABLE_ROLES.contains(roleName)) {
            throw new BadRequestException("This role cannot be assigned here");
        }
        if (userId == adminId) {
            throw new ForbiddenException("You cannot change your own roles");
        }
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
        Set<Role> roles = user.getRoles();
        boolean has = roles.stream().anyMatch(role -> role.getName().equals(roleName));
        if (grant && !has) {
            user.addRole(roleRepository.findByName(roleName)
                    .orElseThrow(() -> new IllegalStateException("Role is missing in the database: " + roleName)));
            log.info("Role granted: role={} userId={} adminId={}", roleName, userId, adminId);
        } else if (!grant && has) {
            roles.removeIf(role -> role.getName().equals(roleName));
            log.info("Role revoked: role={} userId={} adminId={}", roleName, userId, adminId);
        }
    }
}

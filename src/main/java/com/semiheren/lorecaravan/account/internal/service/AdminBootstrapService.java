package com.semiheren.lorecaravan.account.internal.service;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.semiheren.lorecaravan.account.internal.entity.Role;
import com.semiheren.lorecaravan.account.internal.entity.User;
import com.semiheren.lorecaravan.account.internal.event.EmailVerified;
import com.semiheren.lorecaravan.account.internal.repository.RoleRepository;
import com.semiheren.lorecaravan.account.internal.repository.UserRepository;

/**
 * Grants ROLE ADMIN to verified users whose e-mail is listed in {@code lorecaravan.admin.emails}. Idempotent.
 * The role is never revoked when an address is removed from the list (deliberate).
 * Both entry points run in their own (REQUIRES_NEW) transaction via a {@link TransactionTemplate} and catch
 * failures, so a bootstrap error can neither roll back an e-mail verification nor break application startup
 * (a caught exception inside an {@code @Transactional} method would still leave the transaction rollback-only).
 */
@Service
public class AdminBootstrapService {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapService.class);

    private final AdminProperties properties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final TransactionTemplate transactionTemplate;

    public AdminBootstrapService(AdminProperties properties, UserRepository userRepository,
            RoleRepository roleRepository, PlatformTransactionManager transactionManager) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        List<String> emails = properties.emailList();
        if (emails.isEmpty()) {
            return;
        }
        try {
            transactionTemplate.executeWithoutResult(status -> emails
                    .forEach(email -> userRepository.findWithRolesByEmail(email).ifPresent(this::grantIfEligible)));
        } catch (RuntimeException e) {
            log.error("Admin bootstrap failed", e);
        }
    }

    /** Runs after the verifying transaction committed, so a failure here cannot undo the verification. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmailVerified(EmailVerified event) {
        if (properties.emailList().isEmpty()) {
            return;
        }
        try {
            transactionTemplate.executeWithoutResult(
                    status -> userRepository.findWithRolesById(event.userId()).ifPresent(this::grantIfEligible));
        } catch (RuntimeException e) {
            log.error("Admin bootstrap after e-mail verification failed: userId={}", event.userId(), e);
        }
    }

    private void grantIfEligible(User user) {
        if (!user.isEmailVerified() || !properties.emailList().contains(user.getEmail().toLowerCase(Locale.ROOT))) {
            return;
        }
        if (user.getRoles().stream().anyMatch(role -> Role.ADMIN.equals(role.getName()))) {
            return;
        }
        roleRepository.findByName(Role.ADMIN).ifPresentOrElse(role -> {
            user.addRole(role);
            log.info("ADMIN role granted to userId={}", user.getId());
        }, () -> log.error("Role ADMIN is missing"));
    }
}

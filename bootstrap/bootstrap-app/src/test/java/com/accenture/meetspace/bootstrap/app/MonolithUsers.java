package com.accenture.meetspace.bootstrap.app;

import com.accenture.meetspace.user.profile.application.port.out.repository.UserRepository;
import com.accenture.meetspace.user.profile.domain.entities.Admin;
import com.accenture.meetspace.user.profile.domain.entities.Employee;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

class MonolithUsers {

    private final UserRepository userRepository;
    private final TransactionTemplate transaction;

    MonolithUsers(UserRepository userRepository, PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    UUID admin(String username) {
        var id = UUID.randomUUID();
        transaction.executeWithoutResult(status -> userRepository.save(Admin.create(id, UUID.randomUUID(),
                username, username + "@accenture.com", "Test", username, Instant.now())));
        return id;
    }

    UUID employee(String username) {
        var id = UUID.randomUUID();
        transaction.executeWithoutResult(status -> userRepository.save(Employee.create(id, UUID.randomUUID(),
                username, username + "@accenture.com", "Test", username, Instant.now())));
        return id;
    }

    void deactivate(UUID userId) {
        transaction.executeWithoutResult(status -> {
            var user = userRepository.findUser(userId).orElseThrow();
            user.deactivate(UUID.randomUUID(), Instant.now());
            userRepository.save(user);
        });
    }
}

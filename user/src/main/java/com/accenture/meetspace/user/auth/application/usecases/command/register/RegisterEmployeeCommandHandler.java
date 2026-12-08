package com.accenture.meetspace.user.auth.application.usecases.command.register;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.user.auth.domain.exceptions.EmailAlreadyTakenException;
import com.accenture.meetspace.user.auth.domain.exceptions.UsernameAlreadyTakenException;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProvider;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProviderException;
import com.accenture.meetspace.user.profile.application.port.out.repository.UserRepository;
import com.accenture.meetspace.user.profile.domain.entities.Employee;
import com.accenture.meetspace.user.profile.domain.enums.RoleEnum;
import com.accenture.meetspace.user.profile.domain.exceptions.IdentityProviderUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.UUID;

public class RegisterEmployeeCommandHandler
        implements CommandHandler<RegisterEmployeeCommand, RegisterEmployeeResponse> {

    private static final Logger LOGGER = LoggerFactory.getLogger(RegisterEmployeeCommandHandler.class);

    private final UserRepository userRepository;
    private final IdentityProvider identityProvider;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public RegisterEmployeeCommandHandler(UserRepository userRepository, IdentityProvider identityProvider,
                                          DomainEventPublisher eventPublisher, Clock clock) {
        this.userRepository = userRepository;
        this.identityProvider = identityProvider;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public RegisterEmployeeResponse handle(RegisterEmployeeCommand command) {
        if (userRepository.existsByUsername(command.username())) {
            throw new UsernameAlreadyTakenException(command.username());
        }
        if (userRepository.existsByEmail(command.email())) {
            throw new EmailAlreadyTakenException(command.email());
        }
        var keycloakUserId = createIdentity(command);
        try {
            var employee = Employee.create(command.userId(), keycloakUserId, command.username(),
                    command.email(), command.firstName(), command.lastName(), clock.instant());
            userRepository.save(employee);
            eventPublisher.publish(employee.pullDomainEvents());
        } catch (RuntimeException failure) {
            deleteIdentity(keycloakUserId, failure);
            throw failure;
        }
        return new RegisterEmployeeResponse(command.userId());
    }

    private UUID createIdentity(RegisterEmployeeCommand command) {
        try {
            return identityProvider.createUser(command.username(), command.email(), command.password(),
                    command.firstName(), command.lastName(), RoleEnum.EMPLOYEE);
        } catch (IdentityProviderException e) {
            throw new IdentityProviderUnavailableException("the registration of " + command.username(), e);
        }
    }

    private void deleteIdentity(UUID keycloakUserId, RuntimeException failure) {
        try {
            identityProvider.deleteUser(keycloakUserId);
        } catch (IdentityProviderException e) {
            failure.addSuppressed(e);
            LOGGER.error("Keycloak user {} has no profile and could not be deleted, reconcile it manually",
                    keycloakUserId, e);
        }
    }
}

package com.accenture.meetspace.user.profile.application.usecases.command.createinitialadmin;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProvider;
import com.accenture.meetspace.user.profile.application.port.out.repository.UserRepository;
import com.accenture.meetspace.user.profile.domain.entities.Admin;
import com.accenture.meetspace.user.profile.domain.exceptions.InitialAdminNotFoundException;

import java.time.Clock;
import java.util.UUID;

public class CreateInitialAdminCommandHandler
        implements CommandHandler<CreateInitialAdminCommand, CreateInitialAdminResponse> {

    private final UserRepository userRepository;
    private final IdentityProvider identityProvider;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public CreateInitialAdminCommandHandler(UserRepository userRepository, IdentityProvider identityProvider,
                                            DomainEventPublisher eventPublisher, Clock clock) {
        this.userRepository = userRepository;
        this.identityProvider = identityProvider;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public CreateInitialAdminResponse handle(CreateInitialAdminCommand command) {
        var existing = userRepository.findByUsername(command.username());
        if (existing.isPresent()) {
            return new CreateInitialAdminResponse(existing.get().snapshot().id(), false);
        }
        var account = identityProvider.findUser(command.username())
                .orElseThrow(() -> new InitialAdminNotFoundException(command.username()));
        var userId = UUID.randomUUID();
        var admin = Admin.create(userId, account.keycloakUserId(), account.username(), account.email(),
                account.firstName(), account.lastName(), clock.instant());
        userRepository.save(admin);
        eventPublisher.publish(admin.pullDomainEvents());
        return new CreateInitialAdminResponse(userId, true);
    }
}

package com.accenture.meetspace.user.profile.application.usecases.command.changestatus;

import com.accenture.meetspace.bootstrap.application.command.CommandHandler;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProvider;
import com.accenture.meetspace.user.profile.application.port.out.identity.IdentityProviderException;
import com.accenture.meetspace.user.profile.application.port.out.repository.UserRepository;
import com.accenture.meetspace.user.profile.domain.entities.User;
import com.accenture.meetspace.user.profile.domain.exceptions.IdentityProviderUnavailableException;
import com.accenture.meetspace.user.profile.domain.exceptions.UserNotFoundException;

import java.time.Clock;

public class ChangeUserStatusCommandHandler
        implements CommandHandler<ChangeUserStatusCommand, ChangeUserStatusResponse> {

    private final UserRepository userRepository;
    private final IdentityProvider identityProvider;
    private final DomainEventPublisher eventPublisher;
    private final Clock clock;

    public ChangeUserStatusCommandHandler(UserRepository userRepository, IdentityProvider identityProvider,
                                          DomainEventPublisher eventPublisher, Clock clock) {
        this.userRepository = userRepository;
        this.identityProvider = identityProvider;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Override
    public ChangeUserStatusResponse handle(ChangeUserStatusCommand command) {
        var user = userRepository.findUser(command.userId())
                .orElseThrow(() -> new UserNotFoundException(command.userId()));
        if (command.active()) {
            activate(user);
        } else {
            deactivate(user, command);
        }
        return new ChangeUserStatusResponse(command.userId(), command.active());
    }

    private void activate(User user) {
        if (user.activate(clock.instant())) {
            userRepository.save(user);
            eventPublisher.publish(user.pullDomainEvents());
            try {
                identityProvider.enableUser(user.snapshot().keycloakUserId());
            } catch (IdentityProviderException e) {
                throw new IdentityProviderUnavailableException("the activation", e);
            }
        }
    }

    private void deactivate(User user, ChangeUserStatusCommand command) {
        if (user.deactivate(command.actorId(), clock.instant())) {
            userRepository.save(user);
            eventPublisher.publish(user.pullDomainEvents());
            try {
                identityProvider.disableUser(user.snapshot().keycloakUserId());
            } catch (IdentityProviderException e) {
                throw new IdentityProviderUnavailableException("the deactivation", e);
            }
        }
    }
}

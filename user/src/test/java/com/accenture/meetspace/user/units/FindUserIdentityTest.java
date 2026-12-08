package com.accenture.meetspace.user.units;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.user.auth.application.usecases.command.register.RegisterEmployeeCommand;
import com.accenture.meetspace.user.auth.application.usecases.command.register.RegisterEmployeeCommandHandler;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUserByUsernameQuery;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUserByUsernameQueryHandler;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUsernamesQuery;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUsernamesQueryHandler;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.UserIdentity;
import com.accenture.meetspace.user.units.stubs.InMemoryDomainEventPublisher;
import com.accenture.meetspace.user.units.stubs.InMemoryIdentityProvider;
import com.accenture.meetspace.user.units.stubs.InMemoryUserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Find user identities, for the other modules")
class FindUserIdentityTest {

    private final InMemoryUserRepository users = new InMemoryUserRepository();

    private UUID registered(String username) {
        return new RegisterEmployeeCommandHandler(users, new InMemoryIdentityProvider(),
                new InMemoryDomainEventPublisher(), Clock.systemUTC()).handle(
                new RegisterEmployeeCommand(UUID.randomUUID(), username, username + "@accenture.com", "Passw0rd!",
                        "John", "Smith")).userId();
    }

    private void deactivate(UUID userId) {
        var user = users.findUser(userId).orElseThrow();
        user.deactivate(UUID.randomUUID(), Instant.now());
        users.save(user);
    }

    @Test
    @DisplayName("finds a user by username, inactive ones included")
    void findsAUserByUsername() {
        var jsmith = registered("jsmith");
        var retired = registered("retired");
        deactivate(retired);
        var handler = new FindUserByUsernameQueryHandler(users);

        assertThat(handler.handle(new FindUserByUsernameQuery("jsmith")))
                .contains(new UserIdentity(jsmith, "jsmith", true));
        assertThat(handler.handle(new FindUserByUsernameQuery("retired")))
                .contains(new UserIdentity(retired, "retired", false));
        assertThat(handler.handle(new FindUserByUsernameQuery("nobody"))).isEmpty();
    }

    @Test
    @DisplayName("rejects a blank username")
    void rejectsABlankUsername() {
        assertThatThrownBy(() -> new FindUserByUsernameQuery("  "))
                .isInstanceOf(InvalidQueryException.class)
                .hasFieldOrPropertyWithValue("field", "username");
    }

    @Test
    @DisplayName("maps the known ids to their usernames and skips the unknown ones")
    void mapsTheKnownIdsToTheirUsernames() {
        var jsmith = registered("jsmith");
        var akumar = registered("akumar");

        var usernames = new FindUsernamesQueryHandler(users)
                .handle(new FindUsernamesQuery(Set.of(jsmith, akumar, UUID.randomUUID())));

        assertThat(usernames).isEqualTo(Map.of(jsmith, "jsmith", akumar, "akumar"));
    }

    @Test
    @DisplayName("answers an empty set with an empty map")
    void answersAnEmptySetWithAnEmptyMap() {
        assertThat(new FindUsernamesQueryHandler(users).handle(new FindUsernamesQuery(Set.of()))).isEmpty();
    }

    @Test
    @DisplayName("rejects a null id, whatever the kind of set")
    void rejectsANullId() {
        var withNull = new HashSet<UUID>();
        withNull.add(null);

        assertThatThrownBy(() -> new FindUsernamesQuery(withNull))
                .isInstanceOf(InvalidQueryException.class)
                .hasFieldOrPropertyWithValue("field", "userIds");
        assertThatThrownBy(() -> new FindUsernamesQuery(null))
                .isInstanceOf(InvalidQueryException.class);
    }
}

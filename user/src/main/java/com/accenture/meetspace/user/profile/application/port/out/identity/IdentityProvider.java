package com.accenture.meetspace.user.profile.application.port.out.identity;

import com.accenture.meetspace.user.profile.domain.enums.RoleEnum;

import java.util.Optional;
import java.util.UUID;

public interface IdentityProvider {

    UUID createUser(String username, String email, String password, String firstName, String lastName, RoleEnum role)
            throws IdentityProviderException;

    Optional<IdentityUser> findUser(String username);

    void deleteUser(UUID keycloakUserId) throws IdentityProviderException;

    void changeRole(UUID keycloakUserId, RoleEnum role) throws IdentityProviderException;

    void enableUser(UUID keycloakUserId) throws IdentityProviderException;

    void disableUser(UUID keycloakUserId) throws IdentityProviderException;

    Optional<AuthTokens> exchangeCredentials(String username, String password);

    void revokeRefreshToken(String refreshToken);
}

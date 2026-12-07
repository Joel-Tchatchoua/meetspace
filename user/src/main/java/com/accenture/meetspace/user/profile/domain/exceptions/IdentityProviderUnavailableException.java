package com.accenture.meetspace.user.profile.domain.exceptions;

public class IdentityProviderUnavailableException extends ExternalServiceUnavailableException {

    private static final String CODE = "IDENTITY_PROVIDER_UNAVAILABLE";

    public IdentityProviderUnavailableException() {
        super(CODE, "The identity provider is not available");
    }

    public IdentityProviderUnavailableException(String operation, Throwable cause) {
        super(CODE, "The identity provider is not available, " + operation + " was not applied");
        initCause(cause);
    }
}

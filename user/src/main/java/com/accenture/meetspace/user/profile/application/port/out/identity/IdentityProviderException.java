package com.accenture.meetspace.user.profile.application.port.out.identity;

public class IdentityProviderException extends Exception {

    private final IdentityOperation operation;
    private final String subject;

    public IdentityProviderException(IdentityOperation operation, String subject, Throwable cause) {
        super(operation + " failed in the identity provider for " + subject, cause);
        this.operation = operation;
        this.subject = subject;
    }

    public IdentityOperation operation() {
        return operation;
    }

    public String subject() {
        return subject;
    }
}

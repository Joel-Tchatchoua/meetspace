package com.accenture.meetspace.user.shared.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("meetspace.initial-admin")
public record InitialAdminProperties(String username, @DefaultValue("0s") Duration waitFor) {
}

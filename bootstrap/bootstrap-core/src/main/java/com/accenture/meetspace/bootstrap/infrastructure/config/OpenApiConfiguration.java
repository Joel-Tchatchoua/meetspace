package com.accenture.meetspace.bootstrap.infrastructure.config;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = OpenApiConfiguration.BEARER_JWT, type = SecuritySchemeType.HTTP, scheme = "bearer",
        bearerFormat = "JWT", description = "The accessToken returned by POST /api/v1/auth/login")
public class OpenApiConfiguration {

    public static final String BEARER_JWT = "bearer-jwt";

    @Bean
    OpenAPI meetspaceOpenApi() {
        return new OpenAPI().addSecurityItem(new SecurityRequirement().addList(BEARER_JWT));
    }
}

package com.accenture.meetspace.room.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceData;
import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceDataSeeder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("meetspace.room.seed.enabled")
public class ReferenceDataSeedConfiguration {

    private static final String REFERENCE_DATA = "seed/reference-data.json";

    @Bean
    ReferenceDataSeeder referenceDataSeeder(CommandBus commandBus, JsonMapper jsonMapper) {
        try (var json = new ClassPathResource(REFERENCE_DATA).getInputStream()) {
            return new ReferenceDataSeeder(commandBus, jsonMapper.readValue(json, ReferenceData.class));
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read " + REFERENCE_DATA, unreadable);
        }
    }
}

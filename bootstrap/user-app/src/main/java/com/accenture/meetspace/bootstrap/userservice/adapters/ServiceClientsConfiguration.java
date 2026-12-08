package com.accenture.meetspace.bootstrap.userservice.adapters;

import com.accenture.meetspace.user.profile.application.port.out.site.SiteCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.support.OAuth2RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "room", types = RoomServiceClient.class)
public class ServiceClientsConfiguration {

    static final String CLIENT_REGISTRATION = "meetspace-service";

    @Bean
    OAuth2RestClientHttpServiceGroupConfigurer serviceTokenConfigurer(
            ClientRegistrationRepository clientRegistrations, OAuth2AuthorizedClientService authorizedClients) {
        return OAuth2RestClientHttpServiceGroupConfigurer.from(
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(clientRegistrations, authorizedClients));
    }

    @Bean
    SiteCatalog httpSiteCatalog(RoomServiceClient client) {
        return new HttpSiteCatalog(client);
    }
}

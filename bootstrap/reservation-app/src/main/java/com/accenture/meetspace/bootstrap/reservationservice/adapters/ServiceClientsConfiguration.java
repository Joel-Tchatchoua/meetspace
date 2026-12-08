package com.accenture.meetspace.bootstrap.reservationservice.adapters;

import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.support.OAuth2RestClientHttpServiceGroupConfigurer;
import org.springframework.web.service.registry.ImportHttpServices;

@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "room", types = RoomServiceClient.class)
@ImportHttpServices(group = "user", types = UserServiceClient.class)
public class ServiceClientsConfiguration {

    static final String CLIENT_REGISTRATION = "meetspace-service";

    @Bean
    OAuth2RestClientHttpServiceGroupConfigurer serviceTokenConfigurer(
            ClientRegistrationRepository clientRegistrations, OAuth2AuthorizedClientService authorizedClients) {
        return OAuth2RestClientHttpServiceGroupConfigurer.from(
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(clientRegistrations, authorizedClients));
    }

    @Bean
    RoomCatalog httpRoomCatalog(RoomServiceClient client) {
        return new HttpRoomCatalog(client);
    }

    @Bean
    UserDirectory httpUserDirectory(UserServiceClient client) {
        return new HttpUserDirectory(client);
    }
}

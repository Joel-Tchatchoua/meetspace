package com.accenture.meetspace.user.shared.infrastructure.adapters.out.keycloak;

import com.accenture.meetspace.user.profile.domain.exceptions.IdentityProviderUnavailableException;
import com.accenture.meetspace.user.shared.infrastructure.config.KeycloakProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class KeycloakClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(KeycloakClient.class);

    private static final String TOKEN_PATH = "/realms/{realm}/protocol/openid-connect/token";
    private static final String LOGOUT_PATH = "/realms/{realm}/protocol/openid-connect/logout";
    private static final String ADMIN_PATH = "/admin/realms/{realm}";

    public record TokenResponse(@JsonProperty("access_token") String accessToken,
                                @JsonProperty("refresh_token") String refreshToken,
                                @JsonProperty("expires_in") Long expiresIn) {
    }

    private record ServiceToken(String value, Instant renewAt) {

        boolean isValidAt(Instant now) {
            return now.isBefore(renewAt);
        }
    }

    private static final Duration RENEWAL_MARGIN = Duration.ofSeconds(30);

    private final KeycloakProperties properties;
    private final Clock clock;
    private final RestClient http;
    private final AtomicReference<ServiceToken> serviceToken = new AtomicReference<>();

    public KeycloakClient(KeycloakProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.http = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
    }

    public TokenResponse passwordGrant(String username, String password) {
        var form = clientForm();
        form.add("grant_type", "password");
        form.add("username", username);
        form.add("password", password);
        return requestToken(form);
    }

    public void logout(String refreshToken) {
        var form = clientForm();
        form.add("refresh_token", refreshToken);
        http.post()
                .uri(LOGOUT_PATH, properties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    public RestClient.RequestBodySpec admin(HttpMethod method, String path, Object... variables) {
        var uriVariables = new Object[variables.length + 1];
        uriVariables[0] = properties.realm();
        System.arraycopy(variables, 0, uriVariables, 1, variables.length);
        return http.method(method)
                .uri(ADMIN_PATH + path, uriVariables)
                .headers(headers -> headers.setBearerAuth(serviceToken()));
    }

    public <T> T call(Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException e) {
            LOGGER.warn("Keycloak call failed: {}", e.getMessage());
            throw new IdentityProviderUnavailableException();
        }
    }

    public void run(Runnable request) {
        call(() -> {
            request.run();
            return null;
        });
    }

    private String serviceToken() {
        var now = clock.instant();
        var cached = serviceToken.get();
        if (cached != null && cached.isValidAt(now)) {
            return cached.value();
        }
        var form = clientForm();
        form.add("grant_type", "client_credentials");
        var response = requestToken(form);
        if (response.expiresIn() != null) {
            serviceToken.set(new ServiceToken(response.accessToken(),
                    now.plusSeconds(response.expiresIn()).minus(RENEWAL_MARGIN)));
        }
        return response.accessToken();
    }

    private TokenResponse requestToken(MultiValueMap<String, String> form) {
        return http.post()
                .uri(TOKEN_PATH, properties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
    }

    private MultiValueMap<String, String> clientForm() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        return form;
    }
}

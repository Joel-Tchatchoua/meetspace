package com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.user.profile.application.usecases.query.identity.UserIdentity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Internal", description = "Endpoints reserved to the other MeetSpace services")
@RequestMapping("/api/{version}/users")
public interface FindUserByUsernameApi {

    @Operation(summary = "Find the identity of a user by username, inactive accounts included")
    @ApiResponse(responseCode = "200", description = "The identity of the user")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "ACCESS_DENIED")
    @ApiResponse(responseCode = "404", description = "USER_NOT_FOUND")
    @PreAuthorize("hasRole('SERVICE')")
    @GetMapping(path = "/by-username/{username}", version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<UserIdentity> findUserByUsername(@PathVariable String username);
}

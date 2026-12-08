package com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Tag(name = "Internal", description = "Endpoints reserved to the other MeetSpace services")
@RequestMapping("/api/{version}/users")
public interface FindUsernamesApi {

    @Operation(summary = "Find the usernames of users by id; unknown ids are left out")
    @ApiResponse(responseCode = "200", description = "The usernames by user id")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "ACCESS_DENIED")
    @PreAuthorize("hasRole('SERVICE')")
    @GetMapping(path = "/usernames", version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<UUID, String>> findUsernames(@RequestParam Set<UUID> ids);
}

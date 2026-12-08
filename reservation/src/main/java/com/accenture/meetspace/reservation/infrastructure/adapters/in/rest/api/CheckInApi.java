package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@Tag(name = "Reservations", description = "Book and manage meeting room reservations")
@RequestMapping("/api/{version}/reservations")
public interface CheckInApi {

    @Operation(
            summary = "Check in",
            description = "The organizer or an accepted attendee confirms the meeting takes place, from 10 minutes "
                    + "before its start until 15 minutes after it.")
    @ApiResponse(responseCode = "200", description = "The checked-in reservation")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "CHECK_IN_NOT_ALLOWED")
    @ApiResponse(responseCode = "404", description = "RESERVATION_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_CONFIRMED, CHECK_IN_WINDOW_NOT_OPEN, "
            + "CHECK_IN_WINDOW_CLOSED, CONCURRENT_UPDATE")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    @PostMapping(path = "/{id}/check-in", version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ReservationView> checkIn(
            @Parameter(hidden = true) @RequestAttribute(name = AuthenticatedUser.ID_ATTRIBUTE, required = false)
            UUID userId,
            @Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Id of the reservation") @PathVariable UUID id);
}

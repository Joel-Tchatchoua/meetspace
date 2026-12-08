package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.BookReservationRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@Tag(name = "Reservations", description = "Book and manage meeting room reservations")
@RequestMapping("/api/{version}/reservations")
public interface BookReservationApi {

    @Operation(
            summary = "Book a room",
            description = "Books a room for a slot of the site's local day. The booking rules are checked in order "
                    + "and the first one that fails is returned. The attendees are the organizer, the invitees "
                    + "and the external guests.")
    @ApiResponse(responseCode = "201", description = "Reservation booked; its URL is in the Location header")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST, MALFORMED_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "404", description = "ROOM_NOT_FOUND, INVITEE_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "START_IN_PAST, INVALID_DURATION, NON_WORKING_DAY, "
            + "OUTSIDE_BUSINESS_HOURS, ROOM_NOT_ACTIVE, CAPACITY_EXCEEDED, INVITEE_INACTIVE, ORGANIZER_INVITED, "
            + "ROOM_SLOT_TAKEN, ORGANIZER_BUSY, DAILY_QUOTA_EXCEEDED")
    @ApiResponse(responseCode = "503", description = "ROOM_SERVICE_UNAVAILABLE, USER_SERVICE_UNAVAILABLE")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    @PostMapping(version = "v1", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ReservationView> bookReservation(
            @Parameter(hidden = true) @RequestAttribute(name = AuthenticatedUser.ID_ATTRIBUTE, required = false)
            UUID userId,
            @Parameter(hidden = true) Authentication authentication,
            @Valid @RequestBody BookReservationRequest request);
}

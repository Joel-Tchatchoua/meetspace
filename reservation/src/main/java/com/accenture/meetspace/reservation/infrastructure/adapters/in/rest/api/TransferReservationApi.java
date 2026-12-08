package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.TransferReservationRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@Tag(name = "Reservations", description = "Book and manage meeting room reservations")
@RequestMapping("/api/{version}/reservations")
public interface TransferReservationApi {

    @Operation(
            summary = "Hand a reservation over",
            description = "The organizer hands a confirmed reservation over to an active colleague who is free at "
                    + "that time and under the daily quota. The previous organizer becomes an accepted attendee.")
    @ApiResponse(responseCode = "200", description = "The transferred reservation")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST, MALFORMED_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "NOT_ORGANIZER")
    @ApiResponse(responseCode = "404", description = "RESERVATION_NOT_FOUND, USER_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_CONFIRMED, TRANSFER_TO_SELF, USER_INACTIVE, "
            + "NEW_ORGANIZER_BUSY, DAILY_QUOTA_EXCEEDED, CAPACITY_EXCEEDED, CONCURRENT_UPDATE")
    @ApiResponse(responseCode = "503", description = "ROOM_SERVICE_UNAVAILABLE, USER_SERVICE_UNAVAILABLE")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    @PostMapping(path = "/{id}/transfer", version = "v1", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ReservationView> transferReservation(
            @Parameter(hidden = true) @RequestAttribute(name = AuthenticatedUser.ID_ATTRIBUTE, required = false)
            UUID userId,
            @Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Id of the reservation") @PathVariable UUID id,
            @Valid @RequestBody TransferReservationRequest request);
}

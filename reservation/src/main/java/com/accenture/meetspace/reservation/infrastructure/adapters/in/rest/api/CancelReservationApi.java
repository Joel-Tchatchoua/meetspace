package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.CancelReservationRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@Tag(name = "Reservations", description = "Book and manage meeting room reservations")
@RequestMapping("/api/{version}/reservations")
public interface CancelReservationApi {

    @Operation(
            summary = "Cancel a reservation",
            description = "Cancels a confirmed reservation and frees its room. Allowed to its organizer and to "
                    + "administrators. The optional body carries a reason of at most 500 characters.")
    @ApiResponse(responseCode = "200", description = "The cancelled reservation")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST, MALFORMED_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "NOT_ORGANIZER")
    @ApiResponse(responseCode = "404", description = "RESERVATION_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_CONFIRMED, CONCURRENT_UPDATE")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    @DeleteMapping(path = "/{id}", version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ReservationView> cancelReservation(
            @Parameter(hidden = true) @RequestAttribute(name = AuthenticatedUser.ID_ATTRIBUTE, required = false)
            UUID userId,
            @Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Id of the reservation") @PathVariable UUID id,
            @Valid @RequestBody(required = false) CancelReservationRequest request);
}

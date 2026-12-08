package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests.RespondToInvitationRequest;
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
public interface RespondToInvitationApi {

    @Operation(
            summary = "Accept or decline an invitation",
            description = "An invitee of a confirmed reservation answers ACCEPTED or DECLINED, and may change "
                    + "their answer until the meeting ends.")
    @ApiResponse(responseCode = "200", description = "The reservation with my response")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST, MALFORMED_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "NOT_INVITEE")
    @ApiResponse(responseCode = "404", description = "RESERVATION_NOT_FOUND")
    @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_CONFIRMED, RESERVATION_ENDED, "
            + "CONCURRENT_UPDATE")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
    @PostMapping(path = "/{id}/attendees/me/response", version = "v1",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ReservationView> respondToInvitation(
            @Parameter(hidden = true) @RequestAttribute(name = AuthenticatedUser.ID_ATTRIBUTE, required = false)
            UUID userId,
            @Parameter(hidden = true) Authentication authentication,
            @Parameter(description = "Id of the reservation") @PathVariable UUID id,
            @Valid @RequestBody RespondToInvitationRequest request);
}

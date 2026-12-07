package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.infrastructure.web.pagination.PaginationParameters;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Tag(name = "Reservations administration", description = "Every reservation, for administrators")
@RequestMapping("/api/{version}/admin/reservations")
public interface ListAllReservationsApi {

    @Operation(
            summary = "List every reservation",
            description = "One page at a time, filtered by site, room, status and a period they overlap. Sortable "
                    + "by start (default), title and status.")
    @ApiResponse(responseCode = "200", description = "A page of reservations")
    @ApiResponse(responseCode = "400", description = "INVALID_REQUEST")
    @ApiResponse(responseCode = "401", description = "UNAUTHENTICATED")
    @ApiResponse(responseCode = "403", description = "ACCESS_DENIED")
    @PaginationParameters
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<PageResponse<ReservationSummary>> listAllReservations(
            @Parameter(description = "Id of the site") @RequestParam(required = false) UUID siteId,
            @Parameter(description = "Id of the room") @RequestParam(required = false) UUID roomId,
            @Parameter(description = "Statuses to keep; repeat the parameter for several")
            @RequestParam(required = false) Set<ReservationStatus> status,
            @Parameter(description = "Keeps the reservations that end after this instant (ISO-8601, UTC)",
                    example = "2026-11-03T00:00:00Z")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @Parameter(description = "Keeps the reservations that start before this instant (ISO-8601, UTC)",
                    example = "2026-11-04T00:00:00Z")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @Parameter(hidden = true) Pagination pagination);
}

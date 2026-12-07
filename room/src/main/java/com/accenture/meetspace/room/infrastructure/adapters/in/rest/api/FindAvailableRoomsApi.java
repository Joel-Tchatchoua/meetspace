package com.accenture.meetspace.room.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.infrastructure.web.pagination.PaginationParameters;
import com.accenture.meetspace.room.application.usecases.query.room.RoomView;
import com.accenture.meetspace.room.domain.enums.Amenity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

@Tag(name = "Availability", description = "Free rooms and room schedules")
@RequestMapping("/api/{version}/sites/{siteId}/rooms/available")
public interface FindAvailableRoomsApi {

    @Operation(
            summary = "Find the rooms free for a whole slot",
            description = "Returns the active rooms of a site that no active booking overlaps on the slot, "
                    + "one page at a time. The slot is in the site's local time. A meeting that ends exactly "
                    + "when the slot starts does not overlap it. The bookings come from the reservation events "
                    + "and can lag a few seconds behind; the reservation module checks again before it books.")
    @ApiResponse(
            responseCode = "200",
            description = "A page of free rooms",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = PageResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Missing or invalid slot, filter, page, size or sort (code INVALID_REQUEST)",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "404",
            description = "Unknown or deleted site (code SITE_NOT_FOUND)",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PaginationParameters
    @PreAuthorize("isAuthenticated()")
    @GetMapping(version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<PageResponse<RoomView>> findAvailableRooms(
            @Parameter(description = "Id of the site", example = "3f2c8a8e-5b1d-4c47-9a5e-2d8f1b6c7e90")
            @PathVariable UUID siteId,
            @Parameter(description = "Day of the slot, in the site's local time", example = "2026-11-03")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "Start of the slot, in the site's local time", example = "09:00")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime startTime,
            @Parameter(description = "End of the slot, in the site's local time", example = "10:00")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime endTime,
            @Parameter(description = "Minimum capacity, from 1", example = "6")
            @RequestParam(required = false) Integer minCapacity,
            @Parameter(description = "Amenities the room must all have; repeat the parameter for several")
            @RequestParam(required = false) Set<Amenity> amenities,
            @Parameter(hidden = true) Pagination pagination);
}

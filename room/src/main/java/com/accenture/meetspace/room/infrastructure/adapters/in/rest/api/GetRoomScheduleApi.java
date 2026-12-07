package com.accenture.meetspace.room.infrastructure.adapters.in.rest.api;

import com.accenture.meetspace.room.application.usecases.query.schedule.RoomScheduleView;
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
import java.util.UUID;

@Tag(name = "Availability", description = "Free rooms and room schedules")
@RequestMapping("/api/{version}/rooms")
public interface GetRoomScheduleApi {

    @Operation(
            summary = "Get the busy slots of a room for a day",
            description = "Returns the time ranges a room is booked on a day of the site's local time, in UTC "
                    + "and in local time. Never says who booked the room or why.")
    @ApiResponse(
            responseCode = "200",
            description = "The busy slots of the day, earliest first",
            content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = RoomScheduleView.class)))
    @ApiResponse(
            responseCode = "400",
            description = "Missing or invalid date, or an id that is not a UUID (code INVALID_REQUEST)",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "404",
            description = "Unknown or removed room (code ROOM_NOT_FOUND)",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @PreAuthorize("isAuthenticated()")
    @GetMapping(path = "/{id}/schedule", version = "v1", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<RoomScheduleView> getRoomSchedule(
            @Parameter(description = "Id of the room", example = "7b1e2c4d-9a3f-4e8b-b6d2-1c5f8a9e0d34")
            @PathVariable UUID id,
            @Parameter(description = "Day, in the site's local time", example = "2026-11-03")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date);
}

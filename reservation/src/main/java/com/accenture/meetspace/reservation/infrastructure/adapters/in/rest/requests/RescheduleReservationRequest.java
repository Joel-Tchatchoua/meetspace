package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.requests;

import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationCommand;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record RescheduleReservationRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 1000) String description,
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        List<String> inviteeUsernames,
        @PositiveOrZero Integer externalGuests) {

    public RescheduleReservationCommand toCommand(UUID reservationId, UUID userId) {
        return new RescheduleReservationCommand(ReservationId.of(reservationId), userId, title, description, date,
                startTime, endTime, inviteeUsernames, externalGuests);
    }
}

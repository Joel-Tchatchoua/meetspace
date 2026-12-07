package com.accenture.meetspace.reservation.application.usecases.command.reschedule;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;
import static com.accenture.meetspace.reservation.application.usecases.command.shared.MeetingPreconditions.distinctUsernames;
import static com.accenture.meetspace.reservation.application.usecases.command.shared.MeetingPreconditions.requirePositiveOrZero;
import static com.accenture.meetspace.reservation.application.usecases.command.shared.MeetingPreconditions.requireValidSchedule;

public record RescheduleReservationCommand(ReservationId reservationId, UUID userId, String title, String description,
                                           LocalDate date, LocalTime startTime, LocalTime endTime,
                                           List<String> inviteeUsernames, Integer externalGuests)
        implements Command<RescheduleReservationResponse> {

    public RescheduleReservationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(userId, "userId");
        requireValidSchedule(title, date, startTime, endTime);
        inviteeUsernames = distinctUsernames(inviteeUsernames);
        externalGuests = requirePositiveOrZero(externalGuests);
    }

    public MeetingDetails meeting() {
        return new MeetingDetails(title, description, date, startTime, endTime, externalGuests);
    }
}

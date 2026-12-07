package com.accenture.meetspace.reservation.application.usecases.command.book;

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

public record BookReservationCommand(ReservationId reservationId, UUID organizerId, UUID roomId, String title,
                                     String description, LocalDate date, LocalTime startTime, LocalTime endTime,
                                     List<String> inviteeUsernames, Integer externalGuests)
        implements Command<BookReservationResponse> {

    public BookReservationCommand {
        requireNonNull(reservationId, "reservationId");
        requireNonNull(organizerId, "organizerId");
        requireNonNull(roomId, "roomId");
        requireValidSchedule(title, date, startTime, endTime);
        inviteeUsernames = distinctUsernames(inviteeUsernames);
        externalGuests = requirePositiveOrZero(externalGuests);
    }

    public MeetingDetails meeting() {
        return new MeetingDetails(title, description, date, startTime, endTime, externalGuests);
    }
}

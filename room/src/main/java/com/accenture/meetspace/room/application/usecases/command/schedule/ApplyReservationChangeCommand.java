package com.accenture.meetspace.room.application.usecases.command.schedule;

import com.accenture.meetspace.bootstrap.application.command.Command;
import com.accenture.meetspace.room.domain.vo.ReservationChange;

import static com.accenture.meetspace.bootstrap.application.command.CommandPreconditions.requireNonNull;

public record ApplyReservationChangeCommand(ReservationChange change)
        implements Command<ApplyReservationChangeResponse> {

    public ApplyReservationChangeCommand {
        requireNonNull(change, "change");
    }
}

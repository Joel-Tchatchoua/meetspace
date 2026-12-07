package com.accenture.meetspace.room.infrastructure.adapters.in.messaging;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEvent;
import com.accenture.meetspace.bootstrap.infrastructure.messaging.inbound.InboundEventHandler;
import com.accenture.meetspace.room.application.usecases.command.schedule.ApplyReservationChangeCommand;
import com.accenture.meetspace.room.domain.enums.ReservationChangeKind;
import com.accenture.meetspace.room.domain.vo.ReservationChange;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ReservationChangeHandler extends InboundEventHandler<ReservationChangeHandler.ReservationSlot> {

    public static final String QUEUE = "room.reservation-events";

    private final ReservationChangeKind kind;
    private final CommandBus commandBus;

    private ReservationChangeHandler(String eventType, ReservationChangeKind kind, CommandBus commandBus) {
        super(eventType, 1, ReservationSlot.class);
        this.kind = kind;
        this.commandBus = commandBus;
    }

    public static List<InboundEventHandler<?>> all(CommandBus commandBus) {
        return List.of(
                new ReservationChangeHandler("reservation.created", ReservationChangeKind.BOOKED, commandBus),
                new ReservationChangeHandler("reservation.rescheduled", ReservationChangeKind.RESCHEDULED,
                        commandBus),
                new ReservationChangeHandler("reservation.transferred", ReservationChangeKind.TRANSFERRED,
                        commandBus),
                new ReservationChangeHandler("reservation.cancelled", ReservationChangeKind.RELEASED, commandBus),
                new ReservationChangeHandler("reservation.released", ReservationChangeKind.RELEASED, commandBus),
                new ReservationChangeHandler("reservation.completed", ReservationChangeKind.RELEASED, commandBus));
    }

    @Override
    protected void validate(ReservationSlot slot) {
        if (slot.reservationId() == null || slot.roomId() == null || slot.start() == null || slot.end() == null) {
            throw unreadable("its payload lacks reservationId, roomId, start or end");
        }
        if (!slot.end().isAfter(slot.start())) {
            throw unreadable("its end " + slot.end() + " is not after its start " + slot.start());
        }
    }

    @Override
    protected void handle(InboundEvent<ReservationSlot> event) {
        var slot = event.payload();
        commandBus.dispatch(new ApplyReservationChangeCommand(new ReservationChange(slot.reservationId(),
                slot.roomId(), slot.start(), slot.end(), kind, event.sequence())));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReservationSlot(UUID reservationId, UUID roomId, Instant start, Instant end) {
    }
}

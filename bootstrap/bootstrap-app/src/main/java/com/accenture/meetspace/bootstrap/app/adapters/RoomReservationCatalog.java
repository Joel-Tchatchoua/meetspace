package com.accenture.meetspace.bootstrap.app.adapters;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.room.application.usecases.query.room.GetRoomQuery;
import com.accenture.meetspace.room.application.usecases.query.room.RoomView;
import com.accenture.meetspace.room.domain.enums.RoomStatus;
import com.accenture.meetspace.room.domain.exceptions.RoomNotFoundException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

@Component
public class RoomReservationCatalog implements RoomCatalog {

    private final QueryBus queryBus;

    public RoomReservationCatalog(@Lazy QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public Optional<RoomDetails> findById(UUID roomId) {
        try {
            return Optional.of(toDetails(queryBus.ask(new GetRoomQuery(roomId))));
        } catch (RoomNotFoundException unknownRoom) {
            return Optional.empty();
        }
    }

    private static RoomDetails toDetails(RoomView room) {
        return new RoomDetails(room.id(), room.code(), room.name(), room.capacity(),
                room.status() == RoomStatus.ACTIVE, room.site().id(), room.site().name(),
                ZoneId.of(room.site().timeZone()));
    }
}

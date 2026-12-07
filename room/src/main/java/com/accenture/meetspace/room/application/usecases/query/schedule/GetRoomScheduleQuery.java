package com.accenture.meetspace.room.application.usecases.query.schedule;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.Query;

import java.time.LocalDate;
import java.util.UUID;

public record GetRoomScheduleQuery(UUID roomId, LocalDate date) implements Query<RoomScheduleView> {

    public GetRoomScheduleQuery {
        if (roomId == null) {
            throw new InvalidQueryException("roomId", "must not be null");
        }
        if (date == null) {
            throw new InvalidQueryException("date", "must not be null");
        }
    }
}

package com.accenture.meetspace.room.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.room.application.usecases.query.schedule.GetRoomScheduleQuery;
import com.accenture.meetspace.room.application.usecases.query.schedule.RoomScheduleView;
import com.accenture.meetspace.room.infrastructure.adapters.in.rest.api.GetRoomScheduleApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class GetRoomScheduleAction implements GetRoomScheduleApi {

    private final QueryBus queryBus;

    public GetRoomScheduleAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<RoomScheduleView> getRoomSchedule(UUID id, LocalDate date) {
        return ResponseEntity.ok(queryBus.ask(new GetRoomScheduleQuery(id, date)));
    }
}

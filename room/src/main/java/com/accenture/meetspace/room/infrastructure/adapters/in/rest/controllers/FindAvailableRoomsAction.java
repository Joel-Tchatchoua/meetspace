package com.accenture.meetspace.room.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.room.application.usecases.query.room.FindAvailableRoomsQuery;
import com.accenture.meetspace.room.application.usecases.query.room.RoomView;
import com.accenture.meetspace.room.domain.enums.Amenity;
import com.accenture.meetspace.room.infrastructure.adapters.in.rest.api.FindAvailableRoomsApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;

@RestController
public class FindAvailableRoomsAction implements FindAvailableRoomsApi {

    private final QueryBus queryBus;

    public FindAvailableRoomsAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<PageResponse<RoomView>> findAvailableRooms(UUID siteId, LocalDate date, LocalTime startTime,
                                                                     LocalTime endTime, Integer minCapacity,
                                                                     Set<Amenity> amenities, Pagination pagination) {
        return ResponseEntity.ok(queryBus.ask(new FindAvailableRoomsQuery(siteId, date, startTime, endTime,
                minCapacity, amenities, pagination)));
    }
}

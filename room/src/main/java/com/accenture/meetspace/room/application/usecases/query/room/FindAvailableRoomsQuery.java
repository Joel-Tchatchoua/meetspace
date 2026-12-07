package com.accenture.meetspace.room.application.usecases.query.room;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.PaginatedQuery;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.SortOrder;
import com.accenture.meetspace.room.domain.enums.Amenity;
import com.accenture.meetspace.room.domain.vo.Capacity;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record FindAvailableRoomsQuery(UUID siteId, LocalDate date, LocalTime startTime, LocalTime endTime,
                                      Integer minCapacity, Set<Amenity> amenities, Pagination pagination)
        implements PaginatedQuery<PageResponse<RoomView>> {

    public FindAvailableRoomsQuery {
        requireNonNull(siteId, "siteId");
        requireNonNull(date, "date");
        requireNonNull(startTime, "startTime");
        requireNonNull(endTime, "endTime");
        if (!endTime.isAfter(startTime)) {
            throw new InvalidQueryException("endTime", "must be after the start time " + startTime + ", got "
                    + endTime);
        }
        if (minCapacity != null && minCapacity < Capacity.MIN) {
            throw new InvalidQueryException("minCapacity", "must be " + Capacity.MIN + " or greater, got "
                    + minCapacity);
        }
        amenities = amenities == null ? Set.of() : Set.copyOf(amenities);
        pagination = pagination == null ? Pagination.DEFAULT : pagination;
    }

    private static void requireNonNull(Object value, String field) {
        if (value == null) {
            throw new InvalidQueryException(field, "must not be null");
        }
    }

    @Override
    public Map<String, String> sortableColumns() {
        return ListRoomsQuery.SORTABLE_COLUMNS;
    }

    @Override
    public SortOrder defaultSort() {
        return ListRoomsQuery.DEFAULT_SORT;
    }
}

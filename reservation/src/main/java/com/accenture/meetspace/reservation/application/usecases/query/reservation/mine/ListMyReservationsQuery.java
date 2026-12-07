package com.accenture.meetspace.reservation.application.usecases.query.reservation.mine;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.PaginatedQuery;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.SortOrder;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.Period;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationRows;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record ListMyReservationsQuery(UUID organizerId, Set<ReservationStatus> statuses, Period period,
                                      Pagination pagination)
        implements PaginatedQuery<PageResponse<ReservationSummary>> {

    public ListMyReservationsQuery {
        if (organizerId == null) {
            throw new InvalidQueryException("organizerId", "must not be null");
        }
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
        period = period == null ? Period.ANY : period;
        pagination = pagination == null ? Pagination.DEFAULT : pagination;
    }

    @Override
    public Map<String, String> sortableColumns() {
        return ReservationRows.SORTABLE_COLUMNS;
    }

    @Override
    public SortOrder defaultSort() {
        return ReservationRows.DEFAULT_SORT;
    }
}

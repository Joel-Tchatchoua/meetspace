package com.accenture.meetspace.reservation.application.usecases.query.reservation.mine;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationRows;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

public class ListMyReservationsQueryHandler
        implements QueryHandler<ListMyReservationsQuery, PageResponse<ReservationSummary>> {

    private final NamedParameterJdbcTemplate jdbc;
    private final UserDirectory userDirectory;

    public ListMyReservationsQueryHandler(NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        this.jdbc = jdbc;
        this.userDirectory = userDirectory;
    }

    @Override
    public PageResponse<ReservationSummary> handle(ListMyReservationsQuery query) {
        var parameters = new MapSqlParameterSource("organizerId", query.organizerId().toString());
        var where = new StringBuilder(ReservationRows.FROM).append(ReservationRows.NOT_DELETED)
                .append("   and r.organizer_id = :organizerId\n");
        ReservationRows.filter(where, parameters, query.statuses(), query.period());
        var rows = ReservationRows.page(jdbc, query, ReservationRows.COLUMNS, where.toString(), parameters,
                (result, number) -> ReservationRows.Row.from(result));
        return new PageResponse<>(ReservationRows.summaries(userDirectory, rows.content()), rows.page());
    }
}

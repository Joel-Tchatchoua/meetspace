package com.accenture.meetspace.reservation.application.usecases.query.reservation.all;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationRows;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

public class ListAllReservationsQueryHandler
        implements QueryHandler<ListAllReservationsQuery, PageResponse<ReservationSummary>> {

    private final NamedParameterJdbcTemplate jdbc;
    private final UserDirectory userDirectory;

    public ListAllReservationsQueryHandler(NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        this.jdbc = jdbc;
        this.userDirectory = userDirectory;
    }

    @Override
    public PageResponse<ReservationSummary> handle(ListAllReservationsQuery query) {
        var parameters = new MapSqlParameterSource();
        var where = new StringBuilder(ReservationRows.FROM).append(ReservationRows.NOT_DELETED);
        if (query.siteId() != null) {
            where.append("   and r.site_id = :siteId\n");
            parameters.addValue("siteId", query.siteId().toString());
        }
        if (query.roomId() != null) {
            where.append("   and r.room_id = :roomId\n");
            parameters.addValue("roomId", query.roomId().toString());
        }
        ReservationRows.filter(where, parameters, query.statuses(), query.period());
        var rows = ReservationRows.page(jdbc, query, ReservationRows.COLUMNS, where.toString(), parameters,
                (result, number) -> ReservationRows.Row.from(result));
        return new PageResponse<>(ReservationRows.summaries(userDirectory, rows.content()), rows.page());
    }
}

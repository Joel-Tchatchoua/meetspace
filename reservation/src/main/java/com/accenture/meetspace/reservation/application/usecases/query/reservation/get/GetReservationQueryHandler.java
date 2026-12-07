package com.accenture.meetspace.reservation.application.usecases.query.reservation.get;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationRows;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.HashSet;
import java.util.UUID;

public class GetReservationQueryHandler implements QueryHandler<GetReservationQuery, ReservationView> {

    private static final String RESERVATION = ReservationRows.COLUMNS + ReservationRows.FROM
            + ReservationRows.NOT_DELETED + """
               and r.id = :id
               and (:asAdministrator
                    or r.organizer_id = :viewerId
                    or exists (select 1
                                 from reservation_attendees v
                                where v.reservation_id = r.id
                                  and v.user_id = :viewerId
                                  and v.deleted_at is null))
            """;

    private static final String ATTENDEES = """
            select user_id, response
              from reservation_attendees
             where reservation_id = :id
               and deleted_at is null
             order by created_at, id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final UserDirectory userDirectory;

    public GetReservationQueryHandler(NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        this.jdbc = jdbc;
        this.userDirectory = userDirectory;
    }

    @Override
    public ReservationView handle(GetReservationQuery query) {
        var id = query.reservationId().value().toString();
        var parameters = new MapSqlParameterSource("id", id)
                .addValue("viewerId", query.viewerId().toString())
                .addValue("asAdministrator", query.asAdministrator());
        var row = jdbc.query(RESERVATION, parameters, (result, number) -> ReservationRows.Row.from(result))
                .stream()
                .findFirst()
                .orElseThrow(() -> new ReservationNotFoundException(query.reservationId()));
        var attendees = jdbc.query(ATTENDEES, new MapSqlParameterSource("id", id),
                (result, number) -> new Attendance(UUID.fromString(result.getString("user_id")),
                        AttendeeResponse.valueOf(result.getString("response"))));
        var userIds = new HashSet<UUID>();
        userIds.add(row.organizerId());
        attendees.forEach(attendance -> userIds.add(attendance.userId()));
        var usernames = ReservationRows.usernamesOf(userDirectory, userIds);
        var attendeeViews = attendees.stream()
                .map(attendance -> new AttendeeView(attendance.userId(), usernames.get(attendance.userId()),
                        attendance.response()))
                .toList();
        return new ReservationView(row.id(), row.status(), row.title(), row.description(), row.room(), row.site(),
                row.localized(row.start()), row.localized(row.end()),
                ReservationRows.participant(row.organizerId(), usernames), attendeeViews, row.externalGuests(),
                row.attendeeCount(),
                row.cancelledBy() == null ? null
                        : new ReservationView.CancellationView(row.cancelledBy(), row.cancellationReason()),
                row.checkedInBy() == null ? null
                        : new ReservationView.CheckInView(row.checkedInBy(), row.checkedInAt()));
    }

    private record Attendance(UUID userId, AttendeeResponse response) {
    }
}

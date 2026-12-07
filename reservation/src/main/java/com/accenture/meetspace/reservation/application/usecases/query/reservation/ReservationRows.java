package com.accenture.meetspace.reservation.application.usecases.query.reservation;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.PaginatedQuery;
import com.accenture.meetspace.bootstrap.application.query.SortOrder;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;

import static java.util.stream.Collectors.toSet;

final class ReservationRows {

    static final Map<String, String> SORTABLE_COLUMNS = Map.of(
            "start", "r.start_at",
            "title", "r.title",
            "status", "r.status");

    static final SortOrder DEFAULT_SORT = new SortOrder("start", true);

    static final String COLUMNS = """
            select r.id, r.status, r.title, r.description, r.organizer_id,
                   r.room_id, r.booked_room_code, r.booked_room_name,
                   r.site_id, r.booked_site_name, r.booked_site_time_zone,
                   r.start_at, r.end_at, r.external_guests,
                   (select count(*)
                      from reservation_attendees a
                     where a.reservation_id = r.id
                       and a.deleted_at is null) as invitee_count,
                   r.cancelled_by, r.cancellation_reason, r.checked_in_by, r.checked_in_at
            """;

    static final String FROM = """
              from reservations r
            """;

    static final String NOT_DELETED = """
             where r.deleted_at is null
            """;

    private static final int ORGANIZER = 1;
    private static final String TIE_BREAKER = "r.id";

    private ReservationRows() {
    }

    record Row(UUID id, ReservationStatus status, String title, String description, UUID organizerId,
               BookedRoomView room, BookedSiteView site, Instant start, Instant end, int externalGuests,
               int inviteeCount, UUID cancelledBy, String cancellationReason, UUID checkedInBy,
               Instant checkedInAt) {

        static Row from(ResultSet row) throws SQLException {
            return new Row(
                    uuid(row, "id"),
                    ReservationStatus.valueOf(row.getString("status")),
                    row.getString("title"),
                    row.getString("description"),
                    uuid(row, "organizer_id"),
                    new BookedRoomView(uuid(row, "room_id"), row.getString("booked_room_code"),
                            row.getString("booked_room_name")),
                    new BookedSiteView(uuid(row, "site_id"), row.getString("booked_site_name"),
                            row.getString("booked_site_time_zone")),
                    instant(row, "start_at"),
                    instant(row, "end_at"),
                    row.getInt("external_guests"),
                    row.getInt("invitee_count"),
                    uuid(row, "cancelled_by"),
                    row.getString("cancellation_reason"),
                    uuid(row, "checked_in_by"),
                    instant(row, "checked_in_at"));
        }

        ReservationSummary summary(Map<UUID, String> usernames) {
            return new ReservationSummary(id, status, title, room, site, localized(start), localized(end),
                    participant(organizerId, usernames), attendeeCount());
        }

        ReservationView view(List<AttendeeView> attendees, Map<UUID, String> usernames) {
            return new ReservationView(id, status, title, description, room, site, localized(start),
                    localized(end), participant(organizerId, usernames), attendees, externalGuests,
                    attendeeCount(),
                    cancelledBy == null ? null : new ReservationView.CancellationView(cancelledBy, cancellationReason),
                    checkedInBy == null ? null : new ReservationView.CheckInView(checkedInBy, checkedInAt));
        }

        private int attendeeCount() {
            return ORGANIZER + inviteeCount + externalGuests;
        }

        private LocalizedInstant localized(Instant instant) {
            return LocalizedInstant.of(instant, ZoneId.of(site.timeZone()));
        }
    }

    static ParticipantView participant(UUID userId, Map<UUID, String> usernames) {
        return new ParticipantView(userId, usernames.get(userId));
    }

    static void filter(StringBuilder where, MapSqlParameterSource parameters, Set<ReservationStatus> statuses,
                       Period period) {
        if (!statuses.isEmpty()) {
            where.append("   and r.status in (:statuses)\n");
            parameters.addValue("statuses", statuses.stream().map(Enum::name).toList());
        }
        if (period.from() != null) {
            where.append("   and r.end_at > :from\n");
            parameters.addValue("from", utc(period.from()));
        }
        if (period.to() != null) {
            where.append("   and r.start_at < :to\n");
            parameters.addValue("to", utc(period.to()));
        }
    }

    static <T> PageResponse<T> page(NamedParameterJdbcTemplate jdbc, PaginatedQuery<?> query, String columns,
                                    String where, MapSqlParameterSource parameters, RowMapper<T> mapper) {
        var pagination = query.pagination();
        var total = jdbc.queryForObject("select count(*)" + where, parameters, Long.class);
        parameters.addValue("limit", pagination.size());
        parameters.addValue("offset", pagination.offset());
        var content = jdbc.query(columns + where + " order by " + query.orderBy(TIE_BREAKER)
                + " limit :limit offset :offset", parameters, mapper);
        return PageResponse.of(content, pagination, total == null ? 0 : total);
    }

    static List<ReservationSummary> summaries(UserDirectory userDirectory, List<Row> rows) {
        var usernames = usernamesOf(userDirectory, rows.stream().map(Row::organizerId).collect(toSet()));
        return rows.stream().map(row -> row.summary(usernames)).toList();
    }

    static Map<UUID, String> usernamesOf(UserDirectory userDirectory, Set<UUID> userIds) {
        return userIds.isEmpty() ? Map.of() : userDirectory.usernamesOf(userIds);
    }

    static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static UUID uuid(ResultSet row, String column) throws SQLException {
        var value = row.getString(column);
        return value == null ? null : UUID.fromString(value);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column, Calendar.getInstance(TimeZone.getTimeZone(ZoneOffset.UTC)));
        return value == null ? null : value.toInstant();
    }
}

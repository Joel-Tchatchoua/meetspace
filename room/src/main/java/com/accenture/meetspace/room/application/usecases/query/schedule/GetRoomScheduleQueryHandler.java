package com.accenture.meetspace.room.application.usecases.query.schedule;

import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.room.domain.exceptions.RoomNotFoundException;
import com.accenture.meetspace.room.domain.vo.RoomId;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.Map;
import java.util.TimeZone;

public class GetRoomScheduleQueryHandler implements QueryHandler<GetRoomScheduleQuery, RoomScheduleView> {

    private static final String ROOM_TIME_ZONE = """
            select s.time_zone
              from meeting_rooms r
              join sites s on s.id = r.site_id
             where r.id = :roomId
               and r.deleted_at is null
               and s.deleted_at is null
            """;

    private static final String BUSY_SLOTS = """
            select b.start_at, b.end_at
              from room_bookings b
             where b.room_id = :roomId
               and b.active = true
               and b.deleted_at is null
               and b.start_at < :dayEnd
               and b.end_at > :dayStart
             order by b.start_at, b.end_at
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public GetRoomScheduleQueryHandler(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public RoomScheduleView handle(GetRoomScheduleQuery query) {
        var roomId = query.roomId().toString();
        var zone = jdbc.queryForList(ROOM_TIME_ZONE, Map.of("roomId", roomId), String.class).stream()
                .findFirst()
                .map(ZoneId::of)
                .orElseThrow(() -> new RoomNotFoundException(RoomId.of(query.roomId())));
        var parameters = new MapSqlParameterSource("roomId", roomId)
                .addValue("dayStart", utc(query.date().atStartOfDay(zone).toInstant()))
                .addValue("dayEnd", utc(query.date().plusDays(1).atStartOfDay(zone).toInstant()));
        var busy = jdbc.query(BUSY_SLOTS, parameters, (row, rowNumber) -> busySlot(row, zone));
        return new RoomScheduleView(query.roomId(), query.date(), zone.getId(), busy);
    }

    private static RoomScheduleView.BusySlot busySlot(ResultSet row, ZoneId zone) throws SQLException {
        var start = instant(row, "start_at");
        var end = instant(row, "end_at");
        return new RoomScheduleView.BusySlot(start, end, start.atZone(zone).toOffsetDateTime(),
                end.atZone(zone).toOffsetDateTime());
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getTimestamp(column, Calendar.getInstance(TimeZone.getTimeZone(ZoneOffset.UTC))).toInstant();
    }

    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}

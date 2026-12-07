package com.accenture.meetspace.room.application.usecases.query.room;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.room.domain.enums.RoomStatus;
import com.accenture.meetspace.room.domain.exceptions.SiteNotFoundException;
import com.accenture.meetspace.room.domain.vo.SiteId;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

public class FindAvailableRoomsQueryHandler
        implements QueryHandler<FindAvailableRoomsQuery, PageResponse<RoomView>> {

    private static final String SITE_TIME_ZONE = """
            select time_zone
              from sites
             where id = :siteId
               and deleted_at is null
            """;

    private static final String IS_FREE = """
               and r.status = :active
               and not exists (select 1
                                 from room_bookings b
                                where b.room_id = r.id
                                  and b.active = true
                                  and b.deleted_at is null
                                  and b.start_at < :slotEnd
                                  and b.end_at > :slotStart)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public FindAvailableRoomsQueryHandler(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PageResponse<RoomView> handle(FindAvailableRoomsQuery query) {
        var siteId = query.siteId().toString();
        var zone = jdbc.queryForList(SITE_TIME_ZONE, Map.of("siteId", siteId), String.class).stream()
                .findFirst()
                .map(ZoneId::of)
                .orElseThrow(() -> new SiteNotFoundException(SiteId.of(query.siteId())));
        var parameters = new MapSqlParameterSource("siteId", siteId)
                .addValue("active", RoomStatus.ACTIVE.name())
                .addValue("slotStart", utc(query.date().atTime(query.startTime()), zone))
                .addValue("slotEnd", utc(query.date().atTime(query.endTime()), zone));
        var where = new StringBuilder(RoomView.FROM).append(RoomView.ROOMS_OF_SITE).append(IS_FREE);
        if (query.minCapacity() != null) {
            where.append("   and r.capacity >= :minCapacity\n");
            parameters.addValue("minCapacity", query.minCapacity());
        }
        if (!query.amenities().isEmpty()) {
            where.append(RoomView.HAS_EVERY_AMENITY);
            parameters.addValue("amenities", query.amenities().stream().map(Enum::name).toList());
            parameters.addValue("amenityCount", query.amenities().size());
        }
        var pagination = query.pagination();
        var total = jdbc.queryForObject("select count(*)" + where, parameters, Long.class);
        parameters.addValues(Map.of("limit", pagination.size(), "offset", pagination.offset()));
        var rooms = jdbc.query(RoomView.COLUMNS + where + " order by " + query.orderBy("r.id")
                + " limit :limit offset :offset", parameters, RoomView::fromRow);
        return PageResponse.of(RoomView.withAmenities(jdbc, rooms), pagination, total == null ? 0 : total);
    }

    private static LocalDateTime utc(LocalDateTime local, ZoneId zone) {
        return LocalDateTime.ofInstant(local.atZone(zone).toInstant(), ZoneOffset.UTC);
    }
}

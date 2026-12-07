package com.accenture.meetspace.room.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandlerRegistration;
import com.accenture.meetspace.room.application.usecases.query.room.FindAvailableRoomsQuery;
import com.accenture.meetspace.room.application.usecases.query.room.FindAvailableRoomsQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.room.GetRoomQuery;
import com.accenture.meetspace.room.application.usecases.query.room.GetRoomQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.room.ListRoomsQuery;
import com.accenture.meetspace.room.application.usecases.query.room.ListRoomsQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.room.RoomView;
import com.accenture.meetspace.room.application.usecases.query.schedule.GetRoomScheduleQuery;
import com.accenture.meetspace.room.application.usecases.query.schedule.GetRoomScheduleQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.schedule.RoomScheduleView;
import com.accenture.meetspace.room.application.usecases.query.site.GetSiteQuery;
import com.accenture.meetspace.room.application.usecases.query.site.GetSiteQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.site.ListSitesQuery;
import com.accenture.meetspace.room.application.usecases.query.site.ListSitesQueryHandler;
import com.accenture.meetspace.room.application.usecases.query.site.SiteView;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@Configuration(proxyBeanMethods = false)
public class RoomQueryHandlersConfiguration {

    @Bean
    QueryHandlerRegistration<GetSiteQuery, SiteView> getSite(NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(GetSiteQuery.class, new GetSiteQueryHandler(jdbc));
    }

    @Bean
    QueryHandlerRegistration<ListSitesQuery, PageResponse<SiteView>> listSites(NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(ListSitesQuery.class, new ListSitesQueryHandler(jdbc));
    }

    @Bean
    QueryHandlerRegistration<GetRoomQuery, RoomView> getRoom(NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(GetRoomQuery.class, new GetRoomQueryHandler(jdbc));
    }

    @Bean
    QueryHandlerRegistration<ListRoomsQuery, PageResponse<RoomView>> listRooms(NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(ListRoomsQuery.class, new ListRoomsQueryHandler(jdbc));
    }

    @Bean
    QueryHandlerRegistration<FindAvailableRoomsQuery, PageResponse<RoomView>> findAvailableRooms(
            NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(FindAvailableRoomsQuery.class, new FindAvailableRoomsQueryHandler(jdbc));
    }

    @Bean
    QueryHandlerRegistration<GetRoomScheduleQuery, RoomScheduleView> getRoomSchedule(NamedParameterJdbcTemplate jdbc) {
        return new QueryHandlerRegistration<>(GetRoomScheduleQuery.class, new GetRoomScheduleQueryHandler(jdbc));
    }
}

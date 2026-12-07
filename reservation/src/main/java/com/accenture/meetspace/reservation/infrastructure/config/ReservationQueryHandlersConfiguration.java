package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandlerRegistration;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.all.ListAllReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.all.ListAllReservationsQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.GetReservationQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.GetReservationQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.InvitationSummary;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.ListMyInvitationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.ListMyInvitationsQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.mine.ListMyReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.mine.ListMyReservationsQueryHandler;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@Configuration(proxyBeanMethods = false)
public class ReservationQueryHandlersConfiguration {

    @Bean
    QueryHandlerRegistration<GetReservationQuery, ReservationView> getReservation(NamedParameterJdbcTemplate jdbc,
                                                                                  UserDirectory userDirectory) {
        return new QueryHandlerRegistration<>(GetReservationQuery.class,
                new GetReservationQueryHandler(jdbc, userDirectory));
    }

    @Bean
    QueryHandlerRegistration<ListMyReservationsQuery, PageResponse<ReservationSummary>> listMyReservations(
            NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        return new QueryHandlerRegistration<>(ListMyReservationsQuery.class,
                new ListMyReservationsQueryHandler(jdbc, userDirectory));
    }

    @Bean
    QueryHandlerRegistration<ListMyInvitationsQuery, PageResponse<InvitationSummary>> listMyInvitations(
            NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        return new QueryHandlerRegistration<>(ListMyInvitationsQuery.class,
                new ListMyInvitationsQueryHandler(jdbc, userDirectory));
    }

    @Bean
    QueryHandlerRegistration<ListAllReservationsQuery, PageResponse<ReservationSummary>> listAllReservations(
            NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        return new QueryHandlerRegistration<>(ListAllReservationsQuery.class,
                new ListAllReservationsQueryHandler(jdbc, userDirectory));
    }
}

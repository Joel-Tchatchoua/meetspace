package com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations;

import com.accenture.meetspace.bootstrap.application.query.PageResponse;
import com.accenture.meetspace.bootstrap.application.query.QueryHandler;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationRows;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static java.util.stream.Collectors.toSet;

public class ListMyInvitationsQueryHandler
        implements QueryHandler<ListMyInvitationsQuery, PageResponse<InvitationSummary>> {

    private static final String COLUMNS = ReservationRows.COLUMNS + """
                 , me.response as my_response
            """;

    private static final String JOIN_MY_INVITATION = """
              join reservation_attendees me
                on me.reservation_id = r.id
               and me.user_id = :inviteeId
               and me.deleted_at is null
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final UserDirectory userDirectory;

    public ListMyInvitationsQueryHandler(NamedParameterJdbcTemplate jdbc, UserDirectory userDirectory) {
        this.jdbc = jdbc;
        this.userDirectory = userDirectory;
    }

    @Override
    public PageResponse<InvitationSummary> handle(ListMyInvitationsQuery query) {
        var parameters = new MapSqlParameterSource("inviteeId", query.inviteeId().toString());
        var where = new StringBuilder(ReservationRows.FROM).append(JOIN_MY_INVITATION)
                .append(ReservationRows.NOT_DELETED);
        if (!query.responses().isEmpty()) {
            where.append("   and me.response in (:responses)\n");
            parameters.addValue("responses", query.responses().stream().map(Enum::name).toList());
        }
        ReservationRows.filter(where, parameters, query.statuses(), query.period());
        var invitations = ReservationRows.page(jdbc, query, COLUMNS, where.toString(), parameters,
                (result, number) -> new Invitation(ReservationRows.Row.from(result),
                        AttendeeResponse.valueOf(result.getString("my_response"))));
        var usernames = ReservationRows.usernamesOf(userDirectory, invitations.content().stream()
                .map(invitation -> invitation.row().organizerId())
                .collect(toSet()));
        return new PageResponse<>(invitations.content().stream()
                .map(invitation -> new InvitationSummary(invitation.row().summary(usernames),
                        invitation.response()))
                .toList(), invitations.page());
    }

    private record Invitation(ReservationRows.Row row, AttendeeResponse response) {
    }
}

package com.accenture.meetspace.reservation.integration;

import com.accenture.meetspace.bootstrap.application.query.InvalidQueryException;
import com.accenture.meetspace.bootstrap.application.query.Pagination;
import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.bootstrap.application.query.SortOrder;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.all.ListAllReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.AttendeeView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.GetReservationQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.get.ReservationView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.InvitationSummary;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.invitations.ListMyInvitationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.mine.ListMyReservationsQuery;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.BookedRoomView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.BookedSiteView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.LocalizedInstant;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ParticipantView;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.Period;
import com.accenture.meetspace.reservation.application.usecases.query.reservation.shared.ReservationSummary;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationNotFoundException;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import com.accenture.meetspace.reservation.domain.vo.MeetingDetails;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@E2ETest
@Import(ReservationQueriesIntegrationTest.Directory.class)
@DisplayName("Reservation queries, on MySQL")
class ReservationQueriesIntegrationTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final UUID EBENE_ID = UUID.randomUUID();
    private static final UUID PORT_LOUIS_ID = UUID.randomUUID();
    private static final RoomDetails DODO = new RoomDetails(UUID.randomUUID(), "R101", "Dodo", 8, true, EBENE_ID,
            "Ebène", MAURITIUS);
    private static final RoomDetails KESTREL = new RoomDetails(UUID.randomUUID(), "R102", "Kestrel", 8, true,
            EBENE_ID, "Ebène", MAURITIUS);
    private static final RoomDetails PIGEON = new RoomDetails(UUID.randomUUID(), "P201", "Pigeon", 8, true,
            PORT_LOUIS_ID, "Port Louis", MAURITIUS);

    @TestConfiguration(proxyBeanMethods = false)
    static class Directory {

        @Bean
        InMemoryUserDirectory inMemoryUserDirectory() {
            return new InMemoryUserDirectory();
        }
    }

    @Autowired
    InMemoryUserDirectory directory;

    @Autowired
    ReservationRepository reservations;

    @Autowired
    QueryBus queryBus;

    @Autowired
    BookingPolicy bookingPolicy;

    @Autowired
    CheckInPolicy checkInPolicy;

    @Autowired
    PlatformTransactionManager transactionManager;

    private UUID alice;
    private UUID bob;
    private UUID carol;
    private UUID stranger;

    @BeforeEach
    void givenUsers() {
        alice = idOf("alice");
        bob = idOf("bob");
        carol = idOf("carol");
        stranger = idOf("stranger");
    }

    private UUID idOf(String username) {
        return directory.idOf(username).orElseGet(() -> directory.add(username, true));
    }

    private static Instant at(String time) {
        return TUESDAY.atTime(LocalTime.parse(time)).atZone(MAURITIUS).toInstant();
    }

    private ReservationId booked(UUID organizerId, RoomDetails room, String title, String start, String end,
                                 int externalGuests, String... invitees) {
        var meeting = new MeetingDetails(title, "Agenda", TUESDAY, LocalTime.parse(start), LocalTime.parse(end),
                externalGuests);
        var reservation = Reservation.book(ReservationId.generate(), organizerId, room, meeting,
                List.of(invitees).stream().map(username -> directory.findByUsername(username).orElseThrow())
                        .toList(),
                new Availability(new RoomAgenda(List.of()), OrganizerAgenda.empty()), bookingPolicy,
                MONDAY_10_AM);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> reservations.save(reservation));
        return reservation.snapshot().id();
    }

    private void change(ReservationId id, Consumer<Reservation> change) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var reservation = reservations.findById(id).orElseThrow();
            change.accept(reservation);
            reservations.save(reservation);
        });
    }

    private static List<String> titles(List<ReservationSummary> summaries) {
        return summaries.stream().map(ReservationSummary::title).toList();
    }

    @Nested
    @DisplayName("GetReservationQuery")
    class GetReservation {

        @Test
        @DisplayName("returns the full view with local times, usernames and the attendee count")
        void returnsTheFullView() {
            var id = booked(alice, DODO, "Sprint planning", "09:00", "10:00", 1, "bob", "carol");

            var view = queryBus.ask(new GetReservationQuery(id, alice, false));

            assertThat(view).isEqualTo(new ReservationView(id.value(), ReservationStatus.CONFIRMED,
                    "Sprint planning", "Agenda", new BookedRoomView(DODO.roomId(), "R101", "Dodo"),
                    new BookedSiteView(EBENE_ID, "Ebène", "Indian/Mauritius"),
                    new LocalizedInstant(Instant.parse("2026-11-03T05:00:00Z"),
                            LocalDateTime.parse("2026-11-03T09:00:00")),
                    new LocalizedInstant(Instant.parse("2026-11-03T06:00:00Z"),
                            LocalDateTime.parse("2026-11-03T10:00:00")),
                    new ParticipantView(alice, "alice"),
                    List.of(new AttendeeView(bob, "bob", AttendeeResponse.INVITED),
                            new AttendeeView(carol, "carol", AttendeeResponse.INVITED)),
                    1, 4, null, null));
        }

        @Test
        @DisplayName("is visible to an attendee and to an administrator")
        void isVisibleToAnAttendeeAndToAnAdministrator() {
            var id = booked(alice, DODO, "Sprint planning", "09:00", "10:00", 0, "bob");

            assertThat(queryBus.ask(new GetReservationQuery(id, bob, false)).id()).isEqualTo(id.value());
            assertThat(queryBus.ask(new GetReservationQuery(id, stranger, true)).id()).isEqualTo(id.value());
        }

        @Test
        @DisplayName("is not found for anyone else")
        void isNotFoundForAnyoneElse() {
            var id = booked(alice, DODO, "Sprint planning", "09:00", "10:00", 0, "bob");

            assertThatThrownBy(() -> queryBus.ask(new GetReservationQuery(id, stranger, false)))
                    .isInstanceOf(ReservationNotFoundException.class);
        }

        @Test
        @DisplayName("shows who cancelled and why")
        void showsWhoCancelledAndWhy() {
            var id = booked(alice, DODO, "Sprint planning", "09:00", "10:00", 0);
            change(id, reservation -> reservation.cancelByOrganizer(alice, "Moved online", MONDAY_10_AM));

            var view = queryBus.ask(new GetReservationQuery(id, alice, false));

            assertThat(view.status()).isEqualTo(ReservationStatus.CANCELLED);
            assertThat(view.cancellation()).isEqualTo(new ReservationView.CancellationView(alice, "Moved online"));
        }

        @Test
        @DisplayName("shows who checked in and when")
        void showsWhoCheckedInAndWhen() {
            var id = booked(alice, DODO, "Sprint planning", "09:00", "10:00", 0, "bob");
            change(id, reservation -> reservation.respond(bob, AttendeeResponse.ACCEPTED, MONDAY_10_AM));
            change(id, reservation -> reservation.checkIn(bob, checkInPolicy, at("08:55")));

            var view = queryBus.ask(new GetReservationQuery(id, alice, false));

            assertThat(view.status()).isEqualTo(ReservationStatus.CHECKED_IN);
            assertThat(view.checkIn()).isEqualTo(new ReservationView.CheckInView(bob, at("08:55")));
            assertThat(view.attendees()).containsExactly(new AttendeeView(bob, "bob", AttendeeResponse.ACCEPTED));
        }
    }

    @Nested
    @DisplayName("ListMyReservationsQuery")
    class ListMyReservations {

        @Test
        @DisplayName("lists only what I organize, sorted by start, with summaries")
        void listsOnlyWhatIOrganize() {
            booked(alice, KESTREL, "Retro", "14:00", "15:00", 0);
            var planning = booked(alice, DODO, "Planning", "09:00", "10:00", 2, "bob");
            booked(bob, PIGEON, "Bob's", "09:00", "10:00", 0);

            var page = queryBus.ask(new ListMyReservationsQuery(alice, null, null, null));

            assertThat(titles(page.content())).containsExactly("Planning", "Retro");
            assertThat(page.content().getFirst()).isEqualTo(new ReservationSummary(planning.value(),
                    ReservationStatus.CONFIRMED, "Planning", new BookedRoomView(DODO.roomId(), "R101", "Dodo"),
                    new BookedSiteView(EBENE_ID, "Ebène", "Indian/Mauritius"),
                    new LocalizedInstant(at("09:00"), LocalDateTime.parse("2026-11-03T09:00:00")),
                    new LocalizedInstant(at("10:00"), LocalDateTime.parse("2026-11-03T10:00:00")),
                    new ParticipantView(alice, "alice"), 4));
            assertThat(page.page().totalElements()).isEqualTo(2);
        }

        @Test
        @DisplayName("filters by status")
        void filtersByStatus() {
            var cancelled = booked(alice, DODO, "Cancelled", "09:00", "10:00", 0);
            booked(alice, KESTREL, "Confirmed", "11:00", "12:00", 0);
            change(cancelled, reservation -> reservation.cancelByOrganizer(alice, null, MONDAY_10_AM));

            var page = queryBus.ask(new ListMyReservationsQuery(alice, Set.of(ReservationStatus.CANCELLED), null,
                    null));

            assertThat(titles(page.content())).containsExactly("Cancelled");
        }

        @Test
        @DisplayName("keeps the reservations that overlap the period, bounds excluded")
        void keepsTheReservationsThatOverlapThePeriod() {
            booked(alice, DODO, "Early", "09:00", "10:00", 0);
            booked(alice, DODO, "Late", "11:00", "12:00", 0);

            assertThat(titles(queryBus.ask(new ListMyReservationsQuery(alice, null,
                    new Period(at("10:00"), at("11:00")), null)).content())).isEmpty();
            assertThat(titles(queryBus.ask(new ListMyReservationsQuery(alice, null,
                    new Period(at("09:59"), at("11:01")), null)).content())).containsExactly("Early", "Late");
            assertThat(titles(queryBus.ask(new ListMyReservationsQuery(alice, null,
                    new Period(at("10:30"), null), null)).content())).containsExactly("Late");
        }

        @Test
        @DisplayName("pages and sorts on demand")
        void pagesAndSortsOnDemand() {
            booked(alice, DODO, "A", "09:00", "10:00", 0);
            booked(alice, DODO, "B", "10:00", "11:00", 0);
            booked(alice, DODO, "C", "11:00", "12:00", 0);

            var page = queryBus.ask(new ListMyReservationsQuery(alice, null, null,
                    new Pagination(1, 2, List.of(new SortOrder("title", false)))));

            assertThat(titles(page.content())).containsExactly("A");
            assertThat(page.page().totalElements()).isEqualTo(3);
            assertThat(page.page().totalPages()).isEqualTo(2);
        }

        @Test
        @DisplayName("rejects an unknown sort and a period that ends before it starts")
        void rejectsAnUnknownSortAndAnInvertedPeriod() {
            assertThatThrownBy(() -> queryBus.ask(new ListMyReservationsQuery(alice, null, null,
                    new Pagination(0, 20, List.of(new SortOrder("organizer", true))))))
                    .isInstanceOf(InvalidQueryException.class);
            assertThatThrownBy(() -> new Period(at("10:00"), at("10:00")))
                    .isInstanceOf(InvalidQueryException.class);
        }
    }

    @Nested
    @DisplayName("ListMyInvitationsQuery")
    class ListMyInvitations {

        @Test
        @DisplayName("lists the reservations I am invited to, with my response")
        void listsTheReservationsIAmInvitedTo() {
            var planning = booked(alice, DODO, "Planning", "09:00", "10:00", 0, "bob");
            var retro = booked(carol, KESTREL, "Retro", "14:00", "15:00", 0, "bob");
            booked(alice, PIGEON, "Without bob", "11:00", "12:00", 0, "carol");
            change(retro, reservation -> reservation.respond(bob, AttendeeResponse.DECLINED, MONDAY_10_AM));

            var page = queryBus.ask(new ListMyInvitationsQuery(bob, null, null, null, null));

            assertThat(page.content()).extracting(InvitationSummary::myResponse)
                    .containsExactly(AttendeeResponse.INVITED, AttendeeResponse.DECLINED);
            assertThat(page.content()).extracting(invitation -> invitation.reservation().id())
                    .containsExactly(planning.value(), retro.value());
            assertThat(page.content().get(1).reservation().organizer()).isEqualTo(new ParticipantView(carol,
                    "carol"));
        }

        @Test
        @DisplayName("filters by my response")
        void filtersByMyResponse() {
            booked(alice, DODO, "Planning", "09:00", "10:00", 0, "bob");
            var retro = booked(carol, KESTREL, "Retro", "14:00", "15:00", 0, "bob");
            change(retro, reservation -> reservation.respond(bob, AttendeeResponse.ACCEPTED, MONDAY_10_AM));

            var page = queryBus.ask(new ListMyInvitationsQuery(bob, Set.of(AttendeeResponse.ACCEPTED), null, null,
                    null));

            assertThat(page.content()).extracting(invitation -> invitation.reservation().title())
                    .containsExactly("Retro");
            assertThat(page.page().totalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("ListAllReservationsQuery")
    class ListAllReservations {

        @Test
        @DisplayName("lists every reservation, filtered by site and room")
        void listsEveryReservationFilteredBySiteAndRoom() {
            booked(alice, DODO, "Dodo", "09:00", "10:00", 0);
            booked(bob, KESTREL, "Kestrel", "09:00", "10:00", 0);
            booked(carol, PIGEON, "Pigeon", "09:00", "10:00", 0);

            assertThat(titles(queryBus.ask(new ListAllReservationsQuery(null, null, null, null,
                    new Pagination(0, 20, List.of(new SortOrder("title", true))))).content()))
                    .containsExactly("Dodo", "Kestrel", "Pigeon");
            assertThat(titles(queryBus.ask(new ListAllReservationsQuery(EBENE_ID, null, null, null,
                    new Pagination(0, 20, List.of(new SortOrder("title", true))))).content()))
                    .containsExactly("Dodo", "Kestrel");
            assertThat(titles(queryBus.ask(new ListAllReservationsQuery(EBENE_ID, KESTREL.roomId(), null, null,
                    null)).content())).containsExactly("Kestrel");
        }
    }
}

package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.bootstrap.application.command.InvalidCommandException;
import com.accenture.meetspace.bootstrap.domain.DomainException;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.domain.entities.Attendee;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.events.ReservationCreated;
import com.accenture.meetspace.reservation.domain.vo.BookedRoom;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import com.accenture.meetspace.reservation.units.stubs.InMemoryDomainEventPublisher;
import com.accenture.meetspace.reservation.units.stubs.InMemoryReservationRepository;
import com.accenture.meetspace.reservation.units.stubs.InMemoryRoomCatalog;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.assertj.core.groups.Tuple;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Book reservation")
class BookReservationTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final LocalDate SATURDAY = LocalDate.of(2026, 11, 7);
    private static final UUID ORGANIZER_ID = UUID.randomUUID();
    private static final UUID ROOM_ID = UUID.randomUUID();
    private static final UUID SITE_ID = UUID.randomUUID();

    private static final BookingPolicy POLICY = new BookingPolicy(Duration.ofMinutes(15), Duration.ofHours(4),
            EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(8, 0), LocalTime.of(19, 0), 4);

    private static RoomDetails room(UUID roomId, String code, int capacity, boolean active) {
        return new RoomDetails(roomId, code, "Dodo", capacity, active, SITE_ID, "Ebène", MAURITIUS);
    }

    private static BookReservationCommand command(LocalDate date, String start, String end, List<String> invitees,
                                                  int externalGuests) {
        return command(ReservationId.generate(), ORGANIZER_ID, ROOM_ID, date, start, end, invitees, externalGuests);
    }

    private static BookReservationCommand command(ReservationId id, UUID organizerId, UUID roomId, LocalDate date,
                                                  String start, String end, List<String> invitees,
                                                  int externalGuests) {
        return new BookReservationCommand(id, organizerId, roomId, "Sprint planning", "Sprint 42", date,
                LocalTime.parse(start), LocalTime.parse(end), invitees, externalGuests);
    }

    @Nested
    @DisplayName("command")
    class Command {

        @Nested
        @DisplayName("is valid")
        class Valid {

            @Test
            @DisplayName("with all its fields")
            void withAllItsFields() {
                var id = ReservationId.generate();

                var command = command(id, ORGANIZER_ID, ROOM_ID, TUESDAY, "09:00", "10:00",
                        List.of("jsmith", "akumar"), 1);

                assertThat(command.reservationId()).isEqualTo(id);
                assertThat(command.organizerId()).isEqualTo(ORGANIZER_ID);
                assertThat(command.roomId()).isEqualTo(ROOM_ID);
                assertThat(command.title()).isEqualTo("Sprint planning");
                assertThat(command.description()).isEqualTo("Sprint 42");
                assertThat(command.date()).isEqualTo(TUESDAY);
                assertThat(command.startTime()).isEqualTo(LocalTime.of(9, 0));
                assertThat(command.endTime()).isEqualTo(LocalTime.of(10, 0));
                assertThat(command.inviteeUsernames()).containsExactly("jsmith", "akumar");
                assertThat(command.externalGuests()).isEqualTo(1);
            }

            @Test
            @DisplayName("without description, invitees or external guests")
            void withoutOptionalFields() {
                var command = new BookReservationCommand(ReservationId.generate(), ORGANIZER_ID, ROOM_ID, "Sync",
                        null, TUESDAY, LocalTime.of(9, 0), LocalTime.of(9, 15), null, null);

                assertThat(command.description()).isNull();
                assertThat(command.inviteeUsernames()).isEmpty();
                assertThat(command.externalGuests()).isZero();
            }

            @Test
            @DisplayName("inviting each colleague only once")
            void invitingEachColleagueOnlyOnce() {
                var command = command(TUESDAY, "09:00", "10:00", List.of("jsmith", "akumar", "jsmith"), 0);

                assertThat(command.inviteeUsernames()).containsExactly("jsmith", "akumar");
            }
        }

        @Nested
        @DisplayName("is rejected")
        class Rejected {

            private void assertRejected(ThrowingCallable creation, String field) {
                assertThatThrownBy(creation)
                        .isInstanceOf(InvalidCommandException.class)
                        .hasFieldOrPropertyWithValue("field", field);
            }

            @Test
            @DisplayName("without reservation id")
            void withoutReservationId() {
                assertRejected(() -> command(null, ORGANIZER_ID, ROOM_ID, TUESDAY, "09:00", "10:00", List.of(), 0),
                        "reservationId");
            }

            @Test
            @DisplayName("without organizer")
            void withoutOrganizer() {
                assertRejected(() -> command(ReservationId.generate(), null, ROOM_ID, TUESDAY, "09:00", "10:00",
                        List.of(), 0), "organizerId");
            }

            @Test
            @DisplayName("without room")
            void withoutRoom() {
                assertRejected(() -> command(ReservationId.generate(), ORGANIZER_ID, null, TUESDAY, "09:00",
                        "10:00", List.of(), 0), "roomId");
            }

            @ParameterizedTest
            @NullAndEmptySource
            @ValueSource(strings = "  ")
            @DisplayName("without title")
            void withoutTitle(String title) {
                assertRejected(() -> new BookReservationCommand(ReservationId.generate(), ORGANIZER_ID, ROOM_ID,
                        title, null, TUESDAY, LocalTime.of(9, 0), LocalTime.of(10, 0), List.of(), 0), "title");
            }

            @Test
            @DisplayName("without date")
            void withoutDate() {
                assertRejected(() -> command(null, "09:00", "10:00", List.of(), 0), "date");
            }

            @Test
            @DisplayName("without start time")
            void withoutStartTime() {
                assertRejected(() -> new BookReservationCommand(ReservationId.generate(), ORGANIZER_ID, ROOM_ID,
                        "Sync", null, TUESDAY, null, LocalTime.of(10, 0), List.of(), 0), "startTime");
            }

            @Test
            @DisplayName("without end time")
            void withoutEndTime() {
                assertRejected(() -> new BookReservationCommand(ReservationId.generate(), ORGANIZER_ID, ROOM_ID,
                        "Sync", null, TUESDAY, LocalTime.of(9, 0), null, List.of(), 0), "endTime");
            }

            @ParameterizedTest
            @CsvSource({"10:00, 10:00", "10:00, 09:00"})
            @DisplayName("when the end is not after the start (rule 1)")
            void whenTheEndIsNotAfterTheStart(String start, String end) {
                assertRejected(() -> command(TUESDAY, start, end, List.of(), 0), "endTime");
            }

            @ParameterizedTest
            @ValueSource(strings = {"09:10", "09:00:30"})
            @DisplayName("when the start is not aligned on 15 minutes (rule 2)")
            void whenTheStartIsNotAligned(String start) {
                assertRejected(() -> command(TUESDAY, start, "10:00", List.of(), 0), "startTime");
            }

            @Test
            @DisplayName("when the end is not aligned on 15 minutes (rule 2)")
            void whenTheEndIsNotAligned() {
                assertRejected(() -> command(TUESDAY, "09:00", "09:50", List.of(), 0), "endTime");
            }

            @Test
            @DisplayName("with a blank invitee username")
            void withABlankInvitee() {
                assertRejected(() -> command(TUESDAY, "09:00", "10:00", Arrays.asList("jsmith", " "), 0),
                        "inviteeUsernames");
            }

            @Test
            @DisplayName("with a negative number of external guests")
            void withNegativeExternalGuests() {
                assertRejected(() -> command(TUESDAY, "09:00", "10:00", List.of(), -1), "externalGuests");
            }
        }
    }

    @Nested
    @DisplayName("handler")
    class Handler {

        private final MutableClock clock = new MutableClock(MONDAY_10_AM);
        private final InMemoryRoomCatalog roomCatalog = new InMemoryRoomCatalog();
        private final InMemoryUserDirectory userDirectory = new InMemoryUserDirectory();
        private final InMemoryReservationRepository reservationRepository = new InMemoryReservationRepository();
        private final InMemoryDomainEventPublisher eventPublisher = new InMemoryDomainEventPublisher();
        private final BookReservationCommandHandler handler = new BookReservationCommandHandler(roomCatalog,
                new InviteeResolver(userDirectory), new AvailabilityLookup(reservationRepository),
                reservationRepository, eventPublisher, POLICY, clock);

        private UUID jsmithId;
        private UUID akumarId;

        @BeforeEach
        void givenARoomAndColleagues() {
            roomCatalog.add(room(ROOM_ID, "R101", 8, true));
            jsmithId = userDirectory.add("jsmith", true);
            akumarId = userDirectory.add("akumar", true);
            userDirectory.add("retired", false);
        }

        private BookReservationResponse book(LocalDate date, String start, String end) {
            return handler.handle(command(date, start, end, List.of(), 0));
        }

        private void assertFailsWith(BookReservationCommand command, String code) {
            assertThatThrownBy(() -> handler.handle(command))
                    .isInstanceOf(DomainException.class)
                    .hasFieldOrPropertyWithValue("code", code);
        }

        @Nested
        @DisplayName("succeeds")
        class Succeeds {

            @Test
            @DisplayName("returning the reservation id")
            void returningTheReservationId() {
                var command = command(TUESDAY, "09:00", "10:00", List.of(), 0);

                var response = handler.handle(command);

                assertThat(response).isEqualTo(new BookReservationResponse(command.reservationId().value(), true));
            }

            @Test
            @DisplayName("saving a confirmed reservation with the room as booked")
            void savingAConfirmedReservationWithTheRoomAsBooked() {
                var command = command(TUESDAY, "09:00", "10:00", List.of(), 0);

                handler.handle(command);

                var reservation = reservationRepository.stored(command.reservationId()).orElseThrow();
                assertThat(reservation.organizerId()).isEqualTo(ORGANIZER_ID);
                assertThat(reservation.title()).isEqualTo("Sprint planning");
                assertThat(reservation.description()).isEqualTo("Sprint 42");
                assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
                assertThat(reservation.bookedRoom())
                        .isEqualTo(new BookedRoom(ROOM_ID, SITE_ID, "R101", "Dodo", "Ebène", MAURITIUS));
                assertThat(reservation.slot()).isEqualTo(new TimeSlot(
                        Instant.parse("2026-11-03T05:00:00Z"), Instant.parse("2026-11-03T06:00:00Z")));
            }

            @Test
            @DisplayName("inviting the colleagues and counting every attendee")
            void invitingTheColleaguesAndCountingEveryAttendee() {
                var command = command(TUESDAY, "09:00", "10:00", List.of("jsmith", "akumar"), 1);

                handler.handle(command);

                var reservation = reservationRepository.stored(command.reservationId()).orElseThrow();
                assertThat(reservation.attendees())
                        .extracting(Attendee.Snapshot::userId, Attendee.Snapshot::response)
                        .containsExactly(
                                Tuple.tuple(jsmithId, AttendeeResponse.INVITED),
                                Tuple.tuple(akumarId, AttendeeResponse.INVITED));
                assertThat(reservation.attendees()).extracting(Attendee.Snapshot::id).doesNotContainNull()
                        .doesNotHaveDuplicates();
                assertThat(reservation.externalGuests()).isEqualTo(1);
                assertThat(reservation.attendeeCount()).isEqualTo(4);
            }

            @Test
            @DisplayName("publishing that the reservation was created")
            void publishingThatTheReservationWasCreated() {
                var command = command(TUESDAY, "09:00", "10:00", List.of(), 0);

                handler.handle(command);

                assertThat(eventPublisher.published()).singleElement()
                        .isInstanceOfSatisfying(ReservationCreated.class, event -> {
                            assertThat(event.eventId()).isNotNull();
                            assertThat(event.occurredOn()).isEqualTo(MONDAY_10_AM);
                            assertThat(event.reservationId()).isEqualTo(command.reservationId().value());
                            assertThat(event.organizerId()).isEqualTo(ORGANIZER_ID);
                            assertThat(event.roomId()).isEqualTo(ROOM_ID);
                            assertThat(event.start()).isEqualTo(Instant.parse("2026-11-03T05:00:00Z"));
                            assertThat(event.end()).isEqualTo(Instant.parse("2026-11-03T06:00:00Z"));
                        });
            }

            @Test
            @DisplayName("for a slot right after another booking of the room")
            void forABackToBackSlot() {
                handler.handle(command(ReservationId.generate(), UUID.randomUUID(), ROOM_ID, TUESDAY, "09:00",
                        "10:00", List.of(), 0));

                book(TUESDAY, "10:00", "11:00");

                assertThat(reservationRepository.count()).isEqualTo(2);
            }

            @Test
            @DisplayName("from the opening to the closing of business hours, in two meetings")
            void fromOpeningToClosing() {
                book(TUESDAY, "08:00", "12:00");
                book(TUESDAY, "15:00", "19:00");

                assertThat(reservationRepository.count()).isEqualTo(2);
            }

            @Test
            @DisplayName("for the last reservation allowed on a day")
            void forTheLastReservationAllowedOnADay() {
                book(TUESDAY, "08:00", "09:00");
                book(TUESDAY, "09:00", "10:00");
                book(TUESDAY, "10:00", "11:00");

                book(TUESDAY, "11:00", "12:00");

                assertThat(reservationRepository.count()).isEqualTo(4);
            }

            @Test
            @DisplayName("when another organizer booked another room at the same time")
            void whenAnotherOrganizerBookedAnotherRoomAtTheSameTime() {
                var otherRoom = UUID.randomUUID();
                roomCatalog.add(room(otherRoom, "R102", 8, true));
                handler.handle(command(ReservationId.generate(), UUID.randomUUID(), otherRoom, TUESDAY, "09:00",
                        "10:00", List.of(), 0));

                book(TUESDAY, "09:00", "10:00");

                assertThat(reservationRepository.count()).isEqualTo(2);
            }
        }

        @Nested
        @DisplayName("fails")
        class Fails {

            @Test
            @DisplayName("when the room does not exist (rule 3)")
            void whenTheRoomDoesNotExist() {
                assertFailsWith(command(ReservationId.generate(), ORGANIZER_ID, UUID.randomUUID(), TUESDAY,
                        "09:00", "10:00", List.of(), 0), "ROOM_NOT_FOUND");
            }

            @Test
            @DisplayName("when the room catalog is unavailable (rule 3)")
            void whenTheRoomCatalogIsUnavailable() {
                roomCatalog.goDown();

                assertFailsWith(command(TUESDAY, "09:00", "10:00", List.of(), 0), "ROOM_SERVICE_UNAVAILABLE");
            }

            @Test
            @DisplayName("when the meeting starts now (rule 4)")
            void whenTheMeetingStartsNow() {
                assertFailsWith(command(LocalDate.of(2026, 11, 2), "10:00", "11:00", List.of(), 0),
                        "START_IN_PAST");
            }

            @Test
            @DisplayName("when the meeting started earlier today (rule 4)")
            void whenTheMeetingStartedEarlierToday() {
                assertFailsWith(command(LocalDate.of(2026, 11, 2), "09:00", "11:00", List.of(), 0),
                        "START_IN_PAST");
            }

            @Test
            @DisplayName("when the meeting lasts more than the maximum (rule 5)")
            void whenTheMeetingIsTooLong() {
                assertFailsWith(command(TUESDAY, "08:00", "12:15", List.of(), 0), "INVALID_DURATION");
            }

            @Test
            @DisplayName("when the meeting lasts less than the minimum (rule 5)")
            void whenTheMeetingIsTooShort() {
                var policy = new BookingPolicy(Duration.ofMinutes(30), Duration.ofHours(4),
                        EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(8, 0),
                        LocalTime.of(19, 0), 4);
                var strictHandler = new BookReservationCommandHandler(roomCatalog,
                        new InviteeResolver(userDirectory), new AvailabilityLookup(reservationRepository),
                        reservationRepository, eventPublisher, policy, clock);

                assertThatThrownBy(() -> strictHandler.handle(command(TUESDAY, "09:00", "09:15", List.of(), 0)))
                        .hasFieldOrPropertyWithValue("code", "INVALID_DURATION");
            }

            @Test
            @DisplayName("on a non working day (rule 6)")
            void onANonWorkingDay() {
                assertFailsWith(command(SATURDAY, "09:00", "10:00", List.of(), 0), "NON_WORKING_DAY");
            }

            @ParameterizedTest
            @CsvSource({"07:45, 08:30", "18:30, 19:15"})
            @DisplayName("outside business hours (rule 7)")
            void outsideBusinessHours(String start, String end) {
                assertFailsWith(command(TUESDAY, start, end, List.of(), 0), "OUTSIDE_BUSINESS_HOURS");
            }

            @Test
            @DisplayName("when the room is not active (rule 8)")
            void whenTheRoomIsNotActive() {
                roomCatalog.add(room(ROOM_ID, "R101", 8, false));

                assertFailsWith(command(TUESDAY, "09:00", "10:00", List.of(), 0), "ROOM_NOT_ACTIVE");
            }

            @Test
            @DisplayName("when the attendees exceed the room capacity (rule 9)")
            void whenTheAttendeesExceedTheCapacity() {
                assertFailsWith(command(TUESDAY, "09:00", "10:00", List.of("jsmith", "akumar"), 6),
                        "CAPACITY_EXCEEDED");
            }

            @Test
            @DisplayName("when an invitee does not exist (rule 10)")
            void whenAnInviteeDoesNotExist() {
                assertFailsWith(command(TUESDAY, "09:00", "10:00", List.of("jsmith", "ghost"), 0),
                        "INVITEE_NOT_FOUND");
            }

            @Test
            @DisplayName("when an invitee is not active (rule 10)")
            void whenAnInviteeIsNotActive() {
                assertFailsWith(command(TUESDAY, "09:00", "10:00", List.of("retired"), 0), "INVITEE_INACTIVE");
            }

            @Test
            @DisplayName("when the organizer invites themselves (rule 10)")
            void whenTheOrganizerInvitesThemselves() {
                assertFailsWith(command(ReservationId.generate(), jsmithId, ROOM_ID, TUESDAY, "09:00", "10:00",
                        List.of("jsmith"), 0), "ORGANIZER_INVITED");
            }

            @Test
            @DisplayName("when the room is already booked for an overlapping slot (rule 11)")
            void whenTheRoomIsAlreadyBooked() {
                handler.handle(command(ReservationId.generate(), akumarId, ROOM_ID, TUESDAY, "09:00", "10:00",
                        List.of(), 0));

                assertFailsWith(command(TUESDAY, "09:30", "10:30", List.of(), 0), "ROOM_SLOT_TAKEN");
            }

            @Test
            @DisplayName("when the organizer already has a meeting at the same time (rule 12)")
            void whenTheOrganizerIsBusy() {
                var otherRoom = UUID.randomUUID();
                roomCatalog.add(room(otherRoom, "R102", 8, true));
                book(TUESDAY, "09:00", "10:00");

                assertFailsWith(command(ReservationId.generate(), ORGANIZER_ID, otherRoom, TUESDAY, "09:45",
                        "10:15", List.of(), 0), "ORGANIZER_BUSY");
            }

            @Test
            @DisplayName("when the organizer already has the maximum of reservations that day (rule 13)")
            void whenTheDailyQuotaIsReached() {
                book(TUESDAY, "08:00", "09:00");
                book(TUESDAY, "09:00", "10:00");
                book(TUESDAY, "10:00", "11:00");
                book(TUESDAY, "11:00", "12:00");

                assertFailsWith(command(TUESDAY, "14:00", "15:00", List.of(), 0), "DAILY_QUOTA_EXCEEDED");
            }

            @Test
            @DisplayName("without saving nor publishing anything")
            void withoutSavingNorPublishingAnything() {
                assertThatThrownBy(() -> handler.handle(command(SATURDAY, "09:00", "10:00", List.of(), 0)))
                        .isInstanceOf(DomainException.class);

                assertThat(reservationRepository.count()).isZero();
                assertThat(eventPublisher.published()).isEmpty();
            }
        }

        @Nested
        @DisplayName("checks the rules in order, reporting the first that fails")
        class ChecksTheRulesInOrder {

            private final UUID otherRoom = UUID.randomUUID();

            @BeforeEach
            void givenTheOrganizerFullyBookedOnTuesday() {
                roomCatalog.add(room(otherRoom, "R102", 8, true));
                book(TUESDAY, "08:00", "09:00");
                book(TUESDAY, "09:00", "10:00");
                book(TUESDAY, "10:00", "11:00");
                book(TUESDAY, "11:00", "12:00");
            }

            private void putTheRoomUnderMaintenance() {
                roomCatalog.add(room(ROOM_ID, "R101", 8, false));
            }

            @Test
            @DisplayName("rule 4 before rules 5, 7 to 13")
            void rule4First() {
                putTheRoomUnderMaintenance();
                clock.moveTo(Instant.parse("2026-11-03T09:00:00Z"));

                assertFailsWith(command(TUESDAY, "07:00", "12:00", List.of("ghost"), 10), "START_IN_PAST");
            }

            @Test
            @DisplayName("rule 5 before rules 7 to 13")
            void rule5BeforeTheNextOnes() {
                putTheRoomUnderMaintenance();

                assertFailsWith(command(TUESDAY, "07:00", "12:00", List.of("ghost"), 10), "INVALID_DURATION");
            }

            @Test
            @DisplayName("rule 6 before rules 7 to 10")
            void rule6BeforeTheNextOnes() {
                putTheRoomUnderMaintenance();

                assertFailsWith(command(SATURDAY, "07:00", "08:00", List.of("ghost"), 10), "NON_WORKING_DAY");
            }

            @Test
            @DisplayName("rule 7 before rules 8 to 13")
            void rule7BeforeTheNextOnes() {
                putTheRoomUnderMaintenance();

                assertFailsWith(command(TUESDAY, "07:00", "09:00", List.of("ghost"), 10), "OUTSIDE_BUSINESS_HOURS");
            }

            @Test
            @DisplayName("rule 8 before rules 9 to 13")
            void rule8BeforeTheNextOnes() {
                putTheRoomUnderMaintenance();

                assertFailsWith(command(TUESDAY, "08:00", "09:00", List.of("ghost"), 10), "ROOM_NOT_ACTIVE");
            }

            @Test
            @DisplayName("rule 9 before rules 10 to 13")
            void rule9BeforeTheNextOnes() {
                assertFailsWith(command(TUESDAY, "08:00", "09:00", List.of("ghost"), 10), "CAPACITY_EXCEEDED");
            }

            @Test
            @DisplayName("rule 10 before rules 11 to 13")
            void rule10BeforeTheNextOnes() {
                assertFailsWith(command(TUESDAY, "08:00", "09:00", List.of("ghost"), 0), "INVITEE_NOT_FOUND");
            }

            @Test
            @DisplayName("rule 11 before rules 12 and 13")
            void rule11BeforeTheNextOnes() {
                assertFailsWith(command(TUESDAY, "08:00", "09:00", List.of(), 0), "ROOM_SLOT_TAKEN");
            }

            @Test
            @DisplayName("rule 12 before rule 13")
            void rule12BeforeRule13() {
                assertFailsWith(command(ReservationId.generate(), ORGANIZER_ID, otherRoom, TUESDAY, "08:00",
                        "09:00", List.of(), 0), "ORGANIZER_BUSY");
            }

            @Test
            @DisplayName("rule 13 last")
            void rule13Last() {
                assertFailsWith(command(ReservationId.generate(), ORGANIZER_ID, otherRoom, TUESDAY, "14:00",
                        "15:00", List.of(), 0), "DAILY_QUOTA_EXCEEDED");
            }
        }
    }
}

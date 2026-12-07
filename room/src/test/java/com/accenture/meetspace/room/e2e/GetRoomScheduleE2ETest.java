package com.accenture.meetspace.room.e2e;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.room.application.usecases.command.create.CreateRoomResponse;
import com.accenture.meetspace.room.application.usecases.command.create.CreateSiteResponse;
import com.accenture.meetspace.room.application.usecases.command.schedule.ApplyReservationChangeCommand;
import com.accenture.meetspace.room.domain.enums.ReservationChangeKind;
import com.accenture.meetspace.room.domain.vo.ReservationChange;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

@RoomE2ETest
@DisplayName("GET /api/v1/rooms/{id}/schedule")
class GetRoomScheduleE2ETest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final AtomicLong SEQUENCE = new AtomicLong();

    @Autowired
    RestTestClient client;

    @Autowired
    CommandBus commandBus;

    private UUID dodoId;
    private UUID kestrelId;

    private UUID room(UUID siteId, String code) {
        var response = client.post()
                .uri("/api/v1/sites/{siteId}/rooms", siteId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code, "name", code, "floor", 1, "capacity", 8))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateRoomResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response.roomId();
    }

    private UUID change(UUID reservationId, UUID roomId, LocalDate day, String start, String end,
                        ReservationChangeKind kind) {
        commandBus.dispatch(new ApplyReservationChangeCommand(new ReservationChange(reservationId, roomId,
                day.atTime(LocalTime.parse(start)).atZone(MAURITIUS).toInstant(),
                day.atTime(LocalTime.parse(end)).atZone(MAURITIUS).toInstant(), kind,
                SEQUENCE.incrementAndGet())));
        return reservationId;
    }

    private UUID booked(UUID roomId, LocalDate day, String start, String end) {
        return change(UUID.randomUUID(), roomId, day, start, end, ReservationChangeKind.BOOKED);
    }

    private RestTestClient.ResponseSpec schedule(Object roomId, String query) {
        return client.get()
                .uri("/api/v1/rooms/" + roomId + "/schedule" + query)
                .exchange();
    }

    @BeforeEach
    void givenRooms() {
        var site = client.post()
                .uri("/api/v1/sites")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", "EBN", "name", "Ebène", "address", "Mauritius", "timeZone", MAURITIUS.getId()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateSiteResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(site).isNotNull();
        dodoId = room(site.siteId(), "R101");
        kestrelId = room(site.siteId(), "R102");
    }

    @Test
    @DisplayName("lists the busy slots of the local day, earliest first, in UTC and in local time")
    void listsTheBusySlotsOfTheDay() {
        booked(dodoId, TUESDAY, "14:00", "15:00");
        booked(dodoId, TUESDAY, "09:00", "10:30");

        schedule(dodoId, "?date=" + TUESDAY)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.roomId").isEqualTo(dodoId.toString())
                .jsonPath("$.date").isEqualTo("2026-11-03")
                .jsonPath("$.timeZone").isEqualTo("Indian/Mauritius")
                .jsonPath("$.busy.length()").isEqualTo(2)
                .jsonPath("$.busy[0].start").isEqualTo("2026-11-03T05:00:00Z")
                .jsonPath("$.busy[0].end").isEqualTo("2026-11-03T06:30:00Z")
                .jsonPath("$.busy[0].localStart").isEqualTo("2026-11-03T09:00:00+04:00")
                .jsonPath("$.busy[0].localEnd").isEqualTo("2026-11-03T10:30:00+04:00")
                .jsonPath("$.busy[1].localStart").isEqualTo("2026-11-03T14:00:00+04:00");
    }

    @Test
    @DisplayName("never says who booked the room or why")
    void neverSaysWhoBookedTheRoom() {
        booked(dodoId, TUESDAY, "09:00", "10:00");

        schedule(dodoId, "?date=" + TUESDAY)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.busy[0].length()").isEqualTo(4)
                .jsonPath("$.busy[0].reservationId").doesNotExist()
                .jsonPath("$.busy[0].organizerId").doesNotExist()
                .jsonPath("$.busy[0].title").doesNotExist();
    }

    @Nested
    @DisplayName("leaves out")
    class LeavesOut {

        @Test
        @DisplayName("released bookings, other rooms and other days")
        void releasedBookingsOtherRoomsAndOtherDays() {
            var cancelled = booked(dodoId, TUESDAY, "09:00", "10:00");
            change(cancelled, dodoId, TUESDAY, "09:00", "10:00", ReservationChangeKind.RELEASED);
            booked(kestrelId, TUESDAY, "11:00", "12:00");
            booked(dodoId, TUESDAY.plusDays(1), "11:00", "12:00");

            schedule(dodoId, "?date=" + TUESDAY)
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.busy").isEmpty();
        }
    }

    @Nested
    @DisplayName("rejects")
    class Rejects {

        @Test
        @DisplayName("an unknown room, with 404")
        void anUnknownRoom() {
            schedule(UUID.randomUUID(), "?date=" + TUESDAY)
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("ROOM_NOT_FOUND");
        }

        @Test
        @DisplayName("a missing date, with 400")
        void aMissingDate() {
            schedule(dodoId, "")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("date");
        }
    }

    @Test
    @DisplayName("lists nothing for a free day")
    void listsNothingForAFreeDay() {
        schedule(kestrelId, "?date=" + TUESDAY)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.busy").value(List.class, busy -> assertThat(busy).isEmpty());
    }
}

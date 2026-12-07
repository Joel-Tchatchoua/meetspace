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
@DisplayName("GET /api/v1/sites/{siteId}/rooms/available")
class FindAvailableRoomsE2ETest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    private static final AtomicLong SEQUENCE = new AtomicLong();

    @Autowired
    RestTestClient client;

    @Autowired
    CommandBus commandBus;

    private UUID ebeneId;
    private UUID dodoId;
    private UUID kestrelId;
    private UUID pigeonId;

    private UUID site(String code, String name) {
        var response = client.post()
                .uri("/api/v1/sites")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code, "name", name, "address", "Mauritius", "timeZone", MAURITIUS.getId()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateSiteResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response.siteId();
    }

    private UUID room(UUID siteId, String code, int capacity, List<String> amenities) {
        var response = client.post()
                .uri("/api/v1/sites/{siteId}/rooms", siteId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code, "name", code, "floor", 1, "capacity", capacity, "amenities", amenities))
                .exchange()
                .expectStatus().isCreated()
                .expectBody(CreateRoomResponse.class)
                .returnResult()
                .getResponseBody();
        assertThat(response).isNotNull();
        return response.roomId();
    }

    private UUID booked(UUID roomId, String start, String end) {
        var reservationId = UUID.randomUUID();
        change(reservationId, roomId, start, end, ReservationChangeKind.BOOKED);
        return reservationId;
    }

    private void change(UUID reservationId, UUID roomId, String start, String end, ReservationChangeKind kind) {
        commandBus.dispatch(new ApplyReservationChangeCommand(new ReservationChange(reservationId, roomId,
                TUESDAY.atTime(LocalTime.parse(start)).atZone(MAURITIUS).toInstant(),
                TUESDAY.atTime(LocalTime.parse(end)).atZone(MAURITIUS).toInstant(), kind,
                SEQUENCE.incrementAndGet())));
    }

    private RestTestClient.ResponseSpec available(Object siteId, String query) {
        return client.get()
                .uri("/api/v1/sites/" + siteId + "/rooms/available" + query)
                .exchange();
    }

    private void expectFree(String start, String end, String filters, String... codes) {
        available(ebeneId, "?date=" + TUESDAY + "&startTime=" + start + "&endTime=" + end + filters)
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.content[*].code")
                .value(List.class, found -> assertThat(found).containsExactly((Object[]) codes))
                .jsonPath("$.page.totalElements").isEqualTo(codes.length);
    }

    @BeforeEach
    void givenRooms() {
        ebeneId = site("EBN", "Ebène");
        dodoId = room(ebeneId, "R101", 8, List.of("PROJECTOR", "WHITEBOARD"));
        kestrelId = room(ebeneId, "R102", 4, List.of("WHITEBOARD"));
        pigeonId = room(ebeneId, "R201", 20, List.of("PROJECTOR"));
        room(site("PLU", "Port-Louis"), "R100", 50, List.of("PROJECTOR"));
    }

    @Nested
    @DisplayName("returns")
    class Returns {

        @Test
        @DisplayName("every active room of the site when nothing is booked, sorted by code")
        void everyActiveRoomWhenNothingIsBooked() {
            expectFree("09:00", "10:00", "", "R101", "R102", "R201");
        }

        @Test
        @DisplayName("the rooms free for the whole slot, excluding a room booked on part of it")
        void theRoomsFreeForTheWholeSlot() {
            booked(dodoId, "09:30", "10:30");

            expectFree("09:00", "10:00", "", "R102", "R201");
        }

        @Test
        @DisplayName("a room booked right before or right after the slot (back-to-back)")
        void aRoomBookedBackToBack() {
            booked(dodoId, "08:00", "09:00");
            booked(dodoId, "10:00", "11:00");

            expectFree("09:00", "10:00", "", "R101", "R102", "R201");
        }

        @Test
        @DisplayName("a room again once its booking is cancelled")
        void aRoomAgainOnceItsBookingIsCancelled() {
            var reservationId = booked(dodoId, "09:00", "10:00");

            change(reservationId, dodoId, "09:00", "10:00", ReservationChangeKind.RELEASED);

            expectFree("09:00", "10:00", "", "R101", "R102", "R201");
        }

        @Test
        @DisplayName("a room whose booking was rescheduled elsewhere in the day")
        void aRoomWhoseBookingWasRescheduled() {
            var reservationId = booked(dodoId, "09:00", "10:00");

            change(reservationId, dodoId, "14:00", "15:00", ReservationChangeKind.RESCHEDULED);

            expectFree("09:00", "10:00", "", "R101", "R102", "R201");
            expectFree("14:00", "15:00", "", "R102", "R201");
        }

        @Test
        @DisplayName("only the rooms big enough and with every requested amenity")
        void onlyTheRoomsBigEnoughWithEveryAmenity() {
            expectFree("09:00", "10:00", "&minCapacity=6&amenities=PROJECTOR", "R101", "R201");
            expectFree("09:00", "10:00", "&amenities=PROJECTOR&amenities=WHITEBOARD", "R101");
        }

        @Test
        @DisplayName("one page at a time")
        void onePageAtATime() {
            available(ebeneId, "?date=" + TUESDAY + "&startTime=09:00&endTime=10:00&size=2&sort=capacity,desc")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.content[*].code").value(List.class,
                            found -> assertThat(found).containsExactly("R201", "R101"))
                    .jsonPath("$.page.totalElements").isEqualTo(3)
                    .jsonPath("$.page.totalPages").isEqualTo(2);
        }
    }

    @Test
    @DisplayName("excludes a room in maintenance")
    void excludesARoomInMaintenance() {
        client.patch()
                .uri("/api/v1/rooms/{id}/status", kestrelId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("status", "MAINTENANCE"))
                .exchange()
                .expectStatus().isOk();

        expectFree("09:00", "10:00", "", "R101", "R201");
    }

    @Test
    @DisplayName("reads the slot in the site's local time")
    void readsTheSlotInLocalTime() {
        booked(pigeonId, "09:00", "10:00");

        expectFree("09:00", "10:00", "", "R101", "R102");
        expectFree("05:00", "06:00", "", "R101", "R102", "R201");
    }

    @Nested
    @DisplayName("rejects")
    class Rejects {

        @Test
        @DisplayName("a slot that ends before it starts, with 400")
        void aSlotEndingBeforeItStarts() {
            available(ebeneId, "?date=" + TUESDAY + "&startTime=10:00&endTime=09:00")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("endTime");
        }

        @Test
        @DisplayName("an empty slot, with 400")
        void anEmptySlot() {
            available(ebeneId, "?date=" + TUESDAY + "&startTime=09:00&endTime=09:00")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST");
        }

        @Test
        @DisplayName("a missing date, with 400")
        void aMissingDate() {
            available(ebeneId, "?startTime=09:00&endTime=10:00")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("INVALID_REQUEST")
                    .jsonPath("$.errors[0].field").isEqualTo("date");
        }

        @Test
        @DisplayName("an unknown site, with 404")
        void anUnknownSite() {
            available(UUID.randomUUID(), "?date=" + TUESDAY + "&startTime=09:00&endTime=10:00")
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("SITE_NOT_FOUND");
        }
    }
}

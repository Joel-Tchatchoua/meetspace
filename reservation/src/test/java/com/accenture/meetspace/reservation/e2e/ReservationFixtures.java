package com.accenture.meetspace.reservation.e2e;

import com.accenture.meetspace.bootstrap.test.security.TestJwts;
import com.accenture.meetspace.reservation.domain.vo.RoomDetails;
import com.accenture.meetspace.reservation.units.stubs.InMemoryRoomCatalog;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import com.accenture.meetspace.reservation.units.stubs.MutableClock;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class ReservationFixtures {

    static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    static final Instant MONDAY_10_AM = Instant.parse("2026-11-02T06:00:00Z");
    static final LocalDate MONDAY = LocalDate.of(2026, 11, 2);
    static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);
    static final LocalDate SATURDAY = LocalDate.of(2026, 11, 7);
    static final UUID EBENE_ID = UUID.fromString("3f2c8a8e-5b1d-4c47-9a5e-2d8f1b6c7e90");
    static final UUID PORT_LOUIS_ID = UUID.fromString("9c4d2e1f-7a3b-4c5d-8e9f-0a1b2c3d4e5f");
    static final RoomDetails DODO = new RoomDetails(UUID.fromString("7b1e2c4d-9a3f-4e8b-b6d2-1c5f8a9e0d34"), "R101",
            "Dodo", 4, true, EBENE_ID, "Ebène", MAURITIUS);
    static final RoomDetails KESTREL = new RoomDetails(UUID.fromString("5a6b7c8d-1e2f-4a3b-9c4d-5e6f7a8b9c0d"),
            "R102", "Kestrel", 8, true, EBENE_ID, "Ebène", MAURITIUS);
    static final RoomDetails PIGEON = new RoomDetails(UUID.fromString("1d2e3f4a-5b6c-4d7e-8f9a-0b1c2d3e4f5a"),
            "P201", "Pigeon", 8, true, PORT_LOUIS_ID, "Port Louis", MAURITIUS);
    static final RoomDetails UNDER_MAINTENANCE = new RoomDetails(
            UUID.fromString("2e3f4a5b-6c7d-4e8f-9a0b-1c2d3e4f5a6b"), "R103", "Paille-en-queue", 8, false, EBENE_ID,
            "Ebène", MAURITIUS);
    static final String ALICE = "alice";
    static final String BOB = "bob";
    static final String CAROL = "carol";
    static final String DAVE = "dave";
    static final String RETIRED = "retired";
    static final String ADMIN = "admin";

    private final ApplicationContext context;
    private final TestJwts jwts;
    private final InMemoryUserDirectory directory;
    private final InMemoryRoomCatalog rooms;
    private final MutableClock clock;
    private final JdbcTemplate jdbc;

    ReservationFixtures(ApplicationContext context, TestJwts jwts, InMemoryUserDirectory directory,
                        InMemoryRoomCatalog rooms, MutableClock clock, JdbcTemplate jdbc) {
        this.context = context;
        this.jwts = jwts;
        this.directory = directory;
        this.rooms = rooms;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    void reset() {
        clock.moveTo(MONDAY_10_AM);
        rooms.comeBack();
        List.of(DODO, KESTREL, PIGEON, UNDER_MAINTENANCE).forEach(rooms::add);
        List.of(ALICE, BOB, CAROL, DAVE, ADMIN).forEach(username -> idOf(username, true));
        idOf(RETIRED, false);
    }

    UUID idOf(String username) {
        return directory.idOf(username).orElseThrow();
    }

    private void idOf(String username, boolean active) {
        if (directory.idOf(username).isEmpty()) {
            directory.add(username, active);
        }
    }

    void roomServiceGoesDown() {
        rooms.goDown();
    }

    void moveTo(LocalDate date, String time) {
        clock.moveTo(at(date, time));
    }

    private static Instant at(LocalDate date, String time) {
        return date.atTime(LocalTime.parse(time)).atZone(MAURITIUS).toInstant();
    }

    String bearer(String username) {
        return "Bearer " + (ADMIN.equals(username) ? jwts.admin(username) : jwts.employee(username));
    }

    String serviceBearer(String clientName) {
        return "Bearer " + jwts.service(clientName);
    }

    static Map<String, Object> booking(RoomDetails room, LocalDate date, String start, String end,
                                       String... invitees) {
        var body = new HashMap<String, Object>();
        body.put("roomId", room.roomId());
        body.put("title", "Sprint planning");
        body.put("date", date.toString());
        body.put("startTime", start);
        body.put("endTime", end);
        body.put("inviteeUsernames", List.of(invitees));
        body.put("externalGuests", 0);
        return body;
    }

    RestTestClient.ResponseSpec book(String organizer, Map<String, Object> body) {
        return client().post()
                .uri("/api/v1/reservations")
                .header(HttpHeaders.AUTHORIZATION, bearer(organizer))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange();
    }

    UUID booked(String organizer, Map<String, Object> body) {
        var response = book(organizer, body)
                .expectStatus().isCreated()
                .expectBody(JsonNode.class)
                .returnResult()
                .getResponseBody();
        return UUID.fromString(response.get("id").asString());
    }

    UUID booked(String organizer, RoomDetails room, String start, String end, String... invitees) {
        return booked(organizer, booking(room, TUESDAY, start, end, invitees));
    }

    RestTestClient.ResponseSpec post(String username, String uri, Object body, Object... variables) {
        var request = client().post()
                .uri(uri, variables)
                .header(HttpHeaders.AUTHORIZATION, bearer(username));
        if (body == null) {
            return request.exchange();
        }
        return request.contentType(MediaType.APPLICATION_JSON).body(body).exchange();
    }

    void respond(String invitee, UUID reservationId, String response) {
        post(invitee, "/api/v1/reservations/{id}/attendees/me/response", Map.of("response", response),
                reservationId).expectStatus().isOk();
    }

    List<String> outboxEventsOf(UUID reservationId) {
        return jdbc.queryForList("select event_type from outbox_events where entity_id = ? order by sequence",
                String.class, reservationId.toString());
    }

    RestTestClient client() {
        return context.getBean(RestTestClient.class);
    }
}

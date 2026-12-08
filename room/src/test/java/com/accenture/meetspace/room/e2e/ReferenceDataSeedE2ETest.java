package com.accenture.meetspace.room.e2e;

import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceDataSeeder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import static com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceDataSeeder.roomIdOf;
import static com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceDataSeeder.siteIdOf;
import static org.assertj.core.api.Assertions.assertThat;

@RoomE2ETest
@TestPropertySource(properties = "meetspace.room.seed.enabled=true")
@DisplayName("Amorçage des sites et salles de référence")
class ReferenceDataSeedE2ETest {

    @Autowired
    ReferenceDataSeeder seeder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RestTestClient client;

    @BeforeEach
    void givenTheReferenceDataSeeded() {
        seeder.run(null);
    }

    @Test
    @DisplayName("crée les deux tours NeXTeracom d'Ebène et leurs neuf salles équipées")
    void createsTheSitesAndTheirEquippedRooms() {
        assertThat(count("sites")).isEqualTo(2);
        assertThat(count("meeting_rooms")).isEqualTo(9);
        assertThat(count("meeting_room_amenities")).isEqualTo(25);

        client.get().uri("/api/v1/sites/" + siteIdOf("EBN-NXT1").value())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.name").isEqualTo("NeXTeracom Tower I")
                .jsonPath("$.timeZone").isEqualTo("Indian/Mauritius");
        client.get().uri("/api/v1/rooms/" + roomIdOf("EBN-NXT1", "NXT1-LE-MORNE").value())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.name").isEqualTo("Le Morne")
                .jsonPath("$.capacity").isEqualTo(14)
                .jsonPath("$.amenities.length()").isEqualTo(5);
    }

    @Test
    @DisplayName("ne crée aucun doublon quand il est relancé")
    void createsNoDuplicateWhenRunAgain() {
        seeder.run(null);

        assertThat(count("sites")).isEqualTo(2);
        assertThat(count("meeting_rooms")).isEqualTo(9);
        assertThat(count("meeting_room_amenities")).isEqualTo(25);
    }

    @Test
    @DisplayName("complète une salle supprimée de la base au démarrage suivant")
    void recreatesAMissingRoomOnTheNextRun() {
        jdbc.update("delete from meeting_room_amenities where room_id = ?",
                roomIdOf("EBN-NXT2", "NXT2-BLUE-BAY").value().toString());
        jdbc.update("delete from meeting_rooms where id = ?", roomIdOf("EBN-NXT2", "NXT2-BLUE-BAY").value().toString());

        seeder.run(null);

        assertThat(count("meeting_rooms")).isEqualTo(9);
    }

    private Integer count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}

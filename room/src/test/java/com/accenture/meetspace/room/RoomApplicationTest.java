package com.accenture.meetspace.room;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.bootstrap.test.e2e.E2ETest;
import com.accenture.meetspace.bootstrap.test.integration.DatabaseTables;
import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceDataSeeder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

@E2ETest
@DisplayName("RoomApplication")
class RoomApplicationTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    DataSource dataSource;

    @Test
    @DisplayName("démarre seule avec le socle de bootstrap")
    void startsAloneWithTheBootstrapKernel() {
        assertThat(context.getBean(CommandBus.class)).isNotNull();
        assertThat(context.getBeanNamesForType(RoomApplication.class)).hasSize(1);
    }

    @Test
    @DisplayName("n'amorce aucune donnée de référence sans meetspace.room.seed.enabled")
    void seedsNoReferenceDataByDefault() {
        assertThat(context.getBeanNamesForType(ReferenceDataSeeder.class)).isEmpty();
    }

    @Test
    @DisplayName("ne crée dans sa base que ses tables et celles du socle")
    void ownsOnlyItsTablesAndTheKernelOnes() throws SQLException {
        assertThat(DatabaseTables.of(dataSource))
                .containsExactlyInAnyOrder("sites", "meeting_rooms", "meeting_room_amenities", "room_bookings",
                        "outbox_events", "processed_events");
    }
}

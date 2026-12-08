package com.accenture.meetspace.room.infrastructure.adapters.in.startup;

import com.accenture.meetspace.bootstrap.application.command.CommandBus;
import com.accenture.meetspace.room.application.usecases.command.create.CreateRoomCommand;
import com.accenture.meetspace.room.application.usecases.command.create.CreateSiteCommand;
import com.accenture.meetspace.room.domain.exceptions.RoomCodeAlreadyUsedException;
import com.accenture.meetspace.room.domain.exceptions.SiteCodeAlreadyUsedException;
import com.accenture.meetspace.room.domain.vo.Capacity;
import com.accenture.meetspace.room.domain.vo.RoomId;
import com.accenture.meetspace.room.domain.vo.SiteId;
import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceData.SeedRoom;
import com.accenture.meetspace.room.infrastructure.adapters.in.startup.ReferenceData.SeedSite;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

public class ReferenceDataSeeder implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReferenceDataSeeder.class);

    private final CommandBus commandBus;
    private final ReferenceData referenceData;

    public ReferenceDataSeeder(CommandBus commandBus, ReferenceData referenceData) {
        this.commandBus = commandBus;
        this.referenceData = referenceData;
    }

    public static SiteId siteIdOf(String siteCode) {
        return SiteId.of(stableId("site:" + siteCode));
    }

    public static RoomId roomIdOf(String siteCode, String roomCode) {
        return RoomId.of(stableId("room:" + siteCode + ":" + roomCode));
    }

    @Override
    public void run(ApplicationArguments arguments) {
        var sites = 0;
        var rooms = 0;
        for (var site : referenceData.sites()) {
            if (createSite(site)) {
                sites++;
            }
            for (var room : site.rooms()) {
                if (createRoom(site, room)) {
                    rooms++;
                }
            }
        }
        if (sites + rooms > 0) {
            LOGGER.info("Seeded {} sites and {} meeting rooms", sites, rooms);
        }
    }

    private boolean createSite(SeedSite site) {
        try {
            commandBus.dispatch(new CreateSiteCommand(siteIdOf(site.code()), site.code(), site.name(),
                    site.address(), site.timeZone()));
            return true;
        } catch (SiteCodeAlreadyUsedException alreadySeeded) {
            return false;
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not seed the site {}: {}", site.code(), failure.getMessage());
            return false;
        }
    }

    private boolean createRoom(SeedSite site, SeedRoom room) {
        try {
            commandBus.dispatch(new CreateRoomCommand(roomIdOf(site.code(), room.code()), siteIdOf(site.code()),
                    room.code(), room.name(), room.floor(), new Capacity(room.capacity()), room.amenities()));
            return true;
        } catch (RoomCodeAlreadyUsedException alreadySeeded) {
            return false;
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not seed the room {} of the site {}: {}", room.code(), site.code(),
                    failure.getMessage());
            return false;
        }
    }

    private static UUID stableId(String key) {
        return UUID.nameUUIDFromBytes(("meetspace:" + key).getBytes(UTF_8));
    }
}

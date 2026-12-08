package com.accenture.meetspace.room.infrastructure.adapters.in.startup;

import com.accenture.meetspace.room.domain.enums.Amenity;

import java.util.List;
import java.util.Set;

public record ReferenceData(List<SeedSite> sites) {

    public ReferenceData {
        sites = List.copyOf(sites);
    }

    public record SeedSite(String code, String name, String address, String timeZone, List<SeedRoom> rooms) {

        public SeedSite {
            rooms = List.copyOf(rooms);
        }
    }

    public record SeedRoom(String code, String name, int floor, int capacity, Set<Amenity> amenities) {

        public SeedRoom {
            amenities = Set.copyOf(amenities);
        }
    }
}

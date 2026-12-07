package com.accenture.meetspace.reservation.domain.vo;

import java.util.List;

public record OrganizerAgenda(List<TimeSlot> meetings, int organizedReservations) {

    public OrganizerAgenda {
        meetings = List.copyOf(meetings);
    }

    public static OrganizerAgenda empty() {
        return new OrganizerAgenda(List.of(), 0);
    }

    public boolean isFree(TimeSlot slot) {
        return meetings.stream().noneMatch(slot::overlaps);
    }

    public boolean canOrganizeAnother(int dailyQuota) {
        return organizedReservations < dailyQuota;
    }
}

package com.accenture.meetspace.reservation.application.port.out.repository;

import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ReservationRepository {

    void save(Reservation reservation);

    Optional<Reservation> findById(ReservationId id);

    RoomAgenda roomAgenda(UUID roomId, TimeSlot window, Set<ReservationId> excluded);

    OrganizerAgenda agendaOf(UUID userId, TimeSlot window, Set<ReservationId> excluded);

    List<ReservationId> confirmedStartedBefore(Instant threshold, int limit);

    List<ReservationId> checkedInEndedBy(Instant now, int limit);

    List<ReservationId> upcomingOrganizedBy(UUID organizerId, Instant now);
}

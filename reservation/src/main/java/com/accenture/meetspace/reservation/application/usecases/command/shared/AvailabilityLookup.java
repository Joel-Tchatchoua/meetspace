package com.accenture.meetspace.reservation.application.usecases.command.shared;

import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.vo.Availability;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;

public final class AvailabilityLookup {

    private final ReservationRepository reservationRepository;

    public AvailabilityLookup(ReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    public Availability forNewReservation(UUID roomId, UUID organizerId, LocalDate date, ZoneId zone) {
        return availability(roomId, organizerId, TimeSlot.wholeDay(date, zone), Set.of());
    }

    public Availability forExistingReservation(ReservationId reservationId, UUID roomId, UUID organizerId,
                                               LocalDate date, ZoneId zone) {
        return availability(roomId, organizerId, TimeSlot.wholeDay(date, zone), Set.of(reservationId));
    }

    public OrganizerAgenda agendaOf(UUID userId, ReservationId reservationId, LocalDate date, ZoneId zone) {
        return reservationRepository.agendaOf(userId, TimeSlot.wholeDay(date, zone), Set.of(reservationId));
    }

    private Availability availability(UUID roomId, UUID organizerId, TimeSlot day, Set<ReservationId> excluded) {
        return new Availability(reservationRepository.roomAgenda(roomId, day, excluded),
                reservationRepository.agendaOf(organizerId, day, excluded));
    }
}

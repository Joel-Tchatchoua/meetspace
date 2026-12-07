package com.accenture.meetspace.reservation.units.stubs;

import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public final class InMemoryReservationRepository implements ReservationRepository {

    private final Map<ReservationId, Reservation.Snapshot> reservations = new LinkedHashMap<>();

    @Override
    public void save(Reservation reservation) {
        var snapshot = reservation.snapshot();
        reservations.put(snapshot.id(), snapshot);
    }

    @Override
    public Optional<Reservation> findById(ReservationId id) {
        return stored(id).map(Reservation::restore);
    }

    @Override
    public RoomAgenda roomAgenda(UUID roomId, TimeSlot window, Set<ReservationId> excluded) {
        return new RoomAgenda(within(window, excluded)
                .filter(reservation -> reservation.bookedRoom().roomId().equals(roomId))
                .filter(reservation -> reservation.status().occupiesRoom())
                .map(Reservation.Snapshot::slot)
                .toList());
    }

    @Override
    public OrganizerAgenda agendaOf(UUID userId, TimeSlot window, Set<ReservationId> excluded) {
        var meetings = within(window, excluded)
                .filter(reservation -> reservation.status().occupiesRoom())
                .filter(reservation -> reservation.involves(userId))
                .map(Reservation.Snapshot::slot)
                .toList();
        var organized = (int) within(window, excluded)
                .filter(reservation -> reservation.organizerId().equals(userId))
                .filter(reservation -> !reservation.status().isCancelled())
                .count();
        return new OrganizerAgenda(meetings, organized);
    }

    public Optional<Reservation.Snapshot> stored(ReservationId id) {
        return Optional.ofNullable(reservations.get(id));
    }

    public int count() {
        return reservations.size();
    }

    private Stream<Reservation.Snapshot> within(TimeSlot window, Set<ReservationId> excluded) {
        return reservations.values().stream()
                .filter(reservation -> !excluded.contains(reservation.id()))
                .filter(reservation -> reservation.slot().overlaps(window));
    }
}

package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.repositories;

import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.domain.exceptions.RoomSlotTakenException;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.ReservationId;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.mappers.ReservationModelMapper;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationModel;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
public class JpaReservationRepository implements ReservationRepository {

    private static final String ROOM_OCCUPANCY_INDEX = "uk_room_occupancy_active";
    private static final Set<ReservationStatus> OCCUPYING_ROOM = Arrays.stream(ReservationStatus.values())
            .filter(ReservationStatus::occupiesRoom)
            .collect(Collectors.toUnmodifiableSet());

    private final SpringDataReservationRepository jpaRepository;
    private final ReservationModelMapper mapper;

    public JpaReservationRepository(SpringDataReservationRepository jpaRepository, ReservationModelMapper mapper) {
        this.jpaRepository = jpaRepository;
        this.mapper = mapper;
    }

    @Override
    public void save(Reservation reservation) {
        var snapshot = reservation.snapshot();
        var model = jpaRepository.findById(snapshot.id().value().toString())
                .map(existing -> {
                    mapper.update(existing, snapshot);
                    return existing;
                })
                .orElseGet(() -> mapper.toNewModel(snapshot));
        try {
            jpaRepository.saveAndFlush(model);
        } catch (DataIntegrityViolationException e) {
            if (isRoomOccupancyConflict(e)) {
                throw new RoomSlotTakenException(snapshot.bookedRoom().roomId());
            }
            throw e;
        }
    }

    @Override
    public Optional<Reservation> findById(ReservationId id) {
        return jpaRepository.findForUpdateById(id.value().toString()).map(mapper::toDomain);
    }

    @Override
    public RoomAgenda roomAgenda(UUID roomId, TimeSlot window, Set<ReservationId> excluded) {
        return new RoomAgenda(slotsOf(jpaRepository.findInRoom(roomId.toString(), idsOf(excluded), OCCUPYING_ROOM,
                window.start(), window.end())));
    }

    @Override
    public OrganizerAgenda agendaOf(UUID userId, TimeSlot window, Set<ReservationId> excluded) {
        var meetings = jpaRepository.findAttendedBy(userId.toString(), idsOf(excluded), OCCUPYING_ROOM,
                AttendeeResponse.ACCEPTED, window.start(), window.end());
        var organized = jpaRepository.countOrganizedBy(userId.toString(), idsOf(excluded),
                ReservationStatus.CANCELLED, window.start(), window.end());
        return new OrganizerAgenda(slotsOf(meetings), organized);
    }

    @Override
    public List<ReservationId> confirmedStartedBefore(Instant threshold, int limit) {
        return reservationIds(jpaRepository.findIdsStartedBefore(ReservationStatus.CONFIRMED, threshold,
                Limit.of(limit)));
    }

    @Override
    public List<ReservationId> checkedInEndedBy(Instant now, int limit) {
        return reservationIds(jpaRepository.findIdsEndedBy(ReservationStatus.CHECKED_IN, now, Limit.of(limit)));
    }

    @Override
    public List<ReservationId> upcomingOrganizedBy(UUID organizerId, Instant now) {
        return reservationIds(jpaRepository.findIdsOrganizedFrom(organizerId.toString(), ReservationStatus.CONFIRMED,
                now));
    }

    private static List<ReservationId> reservationIds(List<String> ids) {
        return ids.stream().map(id -> ReservationId.of(UUID.fromString(id))).toList();
    }

    private static Set<String> idsOf(Set<ReservationId> reservations) {
        return reservations.stream().map(id -> id.value().toString()).collect(Collectors.toUnmodifiableSet());
    }

    private static List<TimeSlot> slotsOf(List<ReservationModel> reservations) {
        return reservations.stream()
                .map(reservation -> new TimeSlot(reservation.getStartAt(), reservation.getEndAt()))
                .toList();
    }

    private static boolean isRoomOccupancyConflict(DataIntegrityViolationException exception) {
        var message = exception.getMostSpecificCause().getMessage();
        return message != null && message.contains(ROOM_OCCUPANCY_INDEX);
    }
}

package com.accenture.meetspace.room.infrastructure.adapters.out.persistence.repositories;

import com.accenture.meetspace.room.application.port.out.repository.RoomBookingRepository;
import com.accenture.meetspace.room.domain.entities.RoomBooking;
import com.accenture.meetspace.room.infrastructure.adapters.out.persistence.models.RoomBookingModel;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaRoomBookingRepository implements RoomBookingRepository {

    private final SpringDataRoomBookingRepository jpaRepository;

    public JpaRoomBookingRepository(SpringDataRoomBookingRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<RoomBooking> findByReservationId(UUID reservationId) {
        return jpaRepository.findById(reservationId.toString()).map(JpaRoomBookingRepository::toDomain);
    }

    @Override
    public void save(RoomBooking booking) {
        var snapshot = booking.snapshot();
        var model = jpaRepository.findById(snapshot.reservationId().toString()).orElseGet(() -> {
            var created = new RoomBookingModel();
            created.setId(snapshot.reservationId().toString());
            return created;
        });
        model.setRoomId(snapshot.roomId().toString());
        model.setStartAt(snapshot.start());
        model.setEndAt(snapshot.end());
        model.setActive(snapshot.active());
        model.setLastSequence(snapshot.lastSequence());
        jpaRepository.saveAndFlush(model);
    }

    private static RoomBooking toDomain(RoomBookingModel model) {
        return RoomBooking.restore(new RoomBooking.Snapshot(UUID.fromString(model.getId()),
                UUID.fromString(model.getRoomId()), model.getStartAt(), model.getEndAt(), model.isActive(),
                model.getLastSequence()));
    }
}

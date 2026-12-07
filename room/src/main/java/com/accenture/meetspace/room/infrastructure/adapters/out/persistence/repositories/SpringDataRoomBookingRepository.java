package com.accenture.meetspace.room.infrastructure.adapters.out.persistence.repositories;

import com.accenture.meetspace.room.infrastructure.adapters.out.persistence.models.RoomBookingModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataRoomBookingRepository extends JpaRepository<RoomBookingModel, String> {
}

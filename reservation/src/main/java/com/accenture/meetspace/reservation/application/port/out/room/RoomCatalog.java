package com.accenture.meetspace.reservation.application.port.out.room;

import com.accenture.meetspace.reservation.domain.vo.RoomDetails;

import java.util.Optional;
import java.util.UUID;

public interface RoomCatalog {

    Optional<RoomDetails> findById(UUID roomId);
}

package com.accenture.meetspace.reservation.application.port.out.repository;

import com.accenture.meetspace.reservation.domain.entities.Reservation;
import com.accenture.meetspace.reservation.domain.vo.OrganizerAgenda;
import com.accenture.meetspace.reservation.domain.vo.RoomAgenda;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;

import java.util.UUID;

public interface ReservationRepository {

    void save(Reservation reservation);

    RoomAgenda roomAgenda(UUID roomId, TimeSlot window);

    OrganizerAgenda agendaOf(UUID userId, TimeSlot window);
}

package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models;

import com.accenture.meetspace.bootstrap.infrastructure.persistence.BaseModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "reservation_slots")
@Getter
@Setter
@NoArgsConstructor
public class ReservationSlotModel extends BaseModel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false)
    private ReservationModel reservation;

    @Column(nullable = false, length = 36)
    private String roomId;

    @Column(nullable = false)
    private Instant slotStart;
}

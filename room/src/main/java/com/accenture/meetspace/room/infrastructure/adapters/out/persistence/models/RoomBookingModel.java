package com.accenture.meetspace.room.infrastructure.adapters.out.persistence.models;

import com.accenture.meetspace.bootstrap.infrastructure.persistence.VersionModel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "room_bookings")
@Getter
@Setter
@NoArgsConstructor
public class RoomBookingModel extends VersionModel {

    @Column(name = "room_id", nullable = false, length = 36)
    private String roomId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "last_sequence", nullable = false)
    private long lastSequence;
}

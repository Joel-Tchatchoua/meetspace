package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models;

import com.accenture.meetspace.bootstrap.infrastructure.persistence.VersionModel;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "reservations")
@Getter
@Setter
@NoArgsConstructor
public class ReservationModel extends VersionModel {

    @Column(nullable = false, length = 36)
    private String organizerId;

    @Column(nullable = false, length = 36)
    private String roomId;

    @Column(nullable = false, length = 36)
    private String siteId;

    @Column(nullable = false, length = 50)
    private String bookedRoomCode;

    @Column(nullable = false, length = 100)
    private String bookedRoomName;

    @Column(nullable = false, length = 100)
    private String bookedSiteName;

    @Column(nullable = false, length = 64)
    private String bookedSiteTimeZone;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private Instant startAt;

    @Column(nullable = false)
    private Instant endAt;

    @Column(nullable = false)
    private int externalGuests;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(length = 36)
    private String cancelledBy;

    @Column(length = 500)
    private String cancellationReason;

    @Column(length = 36)
    private String checkedInBy;

    private Instant checkedInAt;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
    @SQLRestriction("deleted_at IS NULL")
    private List<ReservationAttendeeModel> attendees = new ArrayList<>();

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)
    @SQLRestriction("deleted_at IS NULL")
    private List<RoomOccupancyModel> occupancy = new ArrayList<>();
}

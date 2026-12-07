package com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.repositories;

import com.accenture.meetspace.reservation.domain.enums.AttendeeResponse;
import com.accenture.meetspace.reservation.domain.enums.ReservationStatus;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.persistence.models.ReservationModel;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SpringDataReservationRepository extends JpaRepository<ReservationModel, String> {

    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("select r from ReservationModel r where r.id = :id")
    Optional<ReservationModel> findForUpdateById(@Param("id") String id);

    @Query("""
            select r from ReservationModel r
             where r.roomId = :roomId
               and r.id not in :excluded
               and r.status in :statuses
               and r.startAt < :until
               and r.endAt > :from
            """)
    List<ReservationModel> findInRoom(@Param("roomId") String roomId,
                                      @Param("excluded") Collection<String> excluded,
                                      @Param("statuses") Collection<ReservationStatus> statuses,
                                      @Param("from") Instant from, @Param("until") Instant until);

    @Query("""
            select distinct r from ReservationModel r
              left join r.attendees a
             where r.id not in :excluded
               and r.status in :statuses
               and r.startAt < :until
               and r.endAt > :from
               and (r.organizerId = :userId or (a.userId = :userId and a.response = :accepted))
            """)
    List<ReservationModel> findAttendedBy(@Param("userId") String userId,
                                          @Param("excluded") Collection<String> excluded,
                                          @Param("statuses") Collection<ReservationStatus> statuses,
                                          @Param("accepted") AttendeeResponse accepted,
                                          @Param("from") Instant from, @Param("until") Instant until);

    @Query("""
            select count(r) from ReservationModel r
             where r.organizerId = :organizerId
               and r.id not in :excluded
               and r.status <> :cancelled
               and r.startAt < :until
               and r.endAt > :from
            """)
    int countOrganizedBy(@Param("organizerId") String organizerId,
                         @Param("excluded") Collection<String> excluded, @Param("cancelled") ReservationStatus cancelled,
                         @Param("from") Instant from, @Param("until") Instant until);

    @Query("""
            select r.id from ReservationModel r
             where r.status = :status
               and r.startAt < :threshold
             order by r.startAt, r.id
            """)
    List<String> findIdsStartedBefore(@Param("status") ReservationStatus status,
                                      @Param("threshold") Instant threshold, Limit limit);

    @Query("""
            select r.id from ReservationModel r
             where r.status = :status
               and r.endAt <= :now
             order by r.endAt, r.id
            """)
    List<String> findIdsEndedBy(@Param("status") ReservationStatus status, @Param("now") Instant now, Limit limit);

    @Query("""
            select r.id from ReservationModel r
             where r.organizerId = :organizerId
               and r.status = :status
               and r.startAt > :now
             order by r.startAt, r.id
            """)
    List<String> findIdsOrganizedFrom(@Param("organizerId") String organizerId,
                                      @Param("status") ReservationStatus status, @Param("now") Instant now);
}

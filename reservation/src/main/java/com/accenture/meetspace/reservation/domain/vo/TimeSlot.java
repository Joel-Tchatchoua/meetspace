package com.accenture.meetspace.reservation.domain.vo;

import com.accenture.meetspace.reservation.domain.exceptions.InvalidTimeSlotException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public record TimeSlot(Instant start, Instant end) {

    public static final int GRANULARITY_IN_MINUTES = 15;

    public TimeSlot {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new InvalidTimeSlotException(start, end);
        }
    }

    public static TimeSlot of(LocalDate date, LocalTime start, LocalTime end, ZoneId zone) {
        return new TimeSlot(date.atTime(start).atZone(zone).toInstant(), date.atTime(end).atZone(zone).toInstant());
    }

    public static TimeSlot wholeDay(LocalDate date, ZoneId zone) {
        return new TimeSlot(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant());
    }

    public boolean overlaps(TimeSlot other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    public Duration duration() {
        return Duration.between(start, end);
    }

    public boolean startsAfter(Instant instant) {
        return start.isAfter(instant);
    }

    public List<Instant> quarterHours() {
        var step = Duration.ofMinutes(GRANULARITY_IN_MINUTES);
        return Stream.iterate(start, instant -> instant.isBefore(end), instant -> instant.plus(step)).toList();
    }

    public LocalDateTime localStart(ZoneId zone) {
        return LocalDateTime.ofInstant(start, zone);
    }

    public LocalDateTime localEnd(ZoneId zone) {
        return LocalDateTime.ofInstant(end, zone);
    }
}

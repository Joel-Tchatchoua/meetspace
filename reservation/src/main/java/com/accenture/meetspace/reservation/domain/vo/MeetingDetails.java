package com.accenture.meetspace.reservation.domain.vo;

import java.time.LocalDate;
import java.time.LocalTime;

public record MeetingDetails(String title, String description, LocalDate date, LocalTime startTime,
                             LocalTime endTime, int externalGuests) {
}

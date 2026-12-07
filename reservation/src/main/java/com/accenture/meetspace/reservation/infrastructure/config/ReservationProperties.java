package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Set;

@ConfigurationProperties("meetspace.reservation")
public record ReservationProperties(@DefaultValue Booking booking, @DefaultValue CheckIn checkIn,
                                    @DefaultValue Jobs jobs, @DefaultValue Listeners listeners) {

    public record Booking(@DefaultValue("15m") Duration minDuration,
                          @DefaultValue("4h") Duration maxDuration,
                          @DefaultValue({"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY"})
                          Set<DayOfWeek> workingDays,
                          @DefaultValue("08:00") LocalTime opensAt,
                          @DefaultValue("19:00") LocalTime closesAt,
                          @DefaultValue("4") int dailyQuota) {

        public BookingPolicy policy() {
            return new BookingPolicy(minDuration, maxDuration, workingDays, opensAt, closesAt, dailyQuota);
        }
    }

    public record CheckIn(@DefaultValue("10m") Duration opensBeforeStart,
                          @DefaultValue("15m") Duration closesAfterStart) {

        public CheckInPolicy policy() {
            return new CheckInPolicy(opensBeforeStart, closesAfterStart);
        }
    }

    public record Jobs(@DefaultValue("true") boolean enabled,
                       @DefaultValue("500") int batchSize,
                       @DefaultValue("0 * * * * *") String noShowCron,
                       @DefaultValue("30 * * * * *") String completionCron) {
    }

    public record Listeners(@DefaultValue("true") boolean enabled,
                            @DefaultValue("3") int maxRetries,
                            @DefaultValue("1s") Duration retryDelay,
                            @DefaultValue("10s") Duration maxRetryDelay,
                            @DefaultValue("meetspace.events.dlx") String deadLetterExchange) {
    }
}

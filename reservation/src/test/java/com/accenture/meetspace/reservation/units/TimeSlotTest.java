package com.accenture.meetspace.reservation.units;

import com.accenture.meetspace.reservation.domain.exceptions.InvalidTimeSlotException;
import com.accenture.meetspace.reservation.domain.vo.TimeSlot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Time slot")
class TimeSlotTest {

    private static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");
    private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 3);

    private static TimeSlot slot(String start, String end) {
        return TimeSlot.of(TUESDAY, LocalTime.parse(start), LocalTime.parse(end), MAURITIUS);
    }

    @Nested
    @DisplayName("is created")
    class Created {

        @Test
        @DisplayName("from a local date and times in the site time zone")
        void fromLocalTimesInTheSiteTimeZone() {
            var slot = slot("09:00", "10:30");

            assertThat(slot.start()).isEqualTo(Instant.parse("2026-11-03T05:00:00Z"));
            assertThat(slot.end()).isEqualTo(Instant.parse("2026-11-03T06:30:00Z"));
        }

        @Test
        @DisplayName("as the whole local day of the site")
        void asTheWholeLocalDay() {
            var day = TimeSlot.wholeDay(TUESDAY, MAURITIUS);

            assertThat(day.start()).isEqualTo(Instant.parse("2026-11-02T20:00:00Z"));
            assertThat(day.end()).isEqualTo(Instant.parse("2026-11-03T20:00:00Z"));
        }

        @Test
        @DisplayName("rejecting an end that is not after the start")
        void rejectingAnEndNotAfterTheStart() {
            var instant = Instant.parse("2026-11-03T05:00:00Z");

            assertThatThrownBy(() -> new TimeSlot(instant, instant))
                    .isInstanceOf(InvalidTimeSlotException.class)
                    .hasFieldOrPropertyWithValue("code", "INVALID_TIME_SLOT");
        }
    }

    @Nested
    @DisplayName("overlaps")
    class Overlaps {

        @Test
        @DisplayName("a slot that starts during it")
        void aSlotThatStartsDuringIt() {
            assertThat(slot("09:00", "10:00").overlaps(slot("09:45", "11:00"))).isTrue();
        }

        @Test
        @DisplayName("a slot that contains it")
        void aSlotThatContainsIt() {
            assertThat(slot("09:00", "10:00").overlaps(slot("08:00", "12:00"))).isTrue();
        }

        @Test
        @DisplayName("not a slot that ends exactly when it starts")
        void notABackToBackSlotBefore() {
            assertThat(slot("09:00", "10:00").overlaps(slot("08:00", "09:00"))).isFalse();
        }

        @Test
        @DisplayName("not a slot that starts exactly when it ends")
        void notABackToBackSlotAfter() {
            assertThat(slot("09:00", "10:00").overlaps(slot("10:00", "11:00"))).isFalse();
        }
    }

    @Nested
    @DisplayName("tells")
    class Tells {

        @Test
        @DisplayName("its duration")
        void itsDuration() {
            assertThat(slot("09:00", "10:30").duration()).isEqualTo(Duration.ofMinutes(90));
        }

        @Test
        @DisplayName("whether it starts after an instant")
        void whetherItStartsAfterAnInstant() {
            var slot = slot("09:00", "10:00");

            assertThat(slot.startsAfter(Instant.parse("2026-11-03T04:59:59Z"))).isTrue();
            assertThat(slot.startsAfter(Instant.parse("2026-11-03T05:00:00Z"))).isFalse();
        }

        @Test
        @DisplayName("the start of each quarter hour it covers")
        void theStartOfEachQuarterHourItCovers() {
            assertThat(slot("09:00", "10:00").quarterHours()).containsExactly(
                    Instant.parse("2026-11-03T05:00:00Z"),
                    Instant.parse("2026-11-03T05:15:00Z"),
                    Instant.parse("2026-11-03T05:30:00Z"),
                    Instant.parse("2026-11-03T05:45:00Z"));
        }

        @Test
        @DisplayName("its local start and end in a time zone")
        void itsLocalStartAndEnd() {
            var slot = slot("09:00", "10:30");

            assertThat(slot.localStart(MAURITIUS)).isEqualTo(LocalDateTime.of(TUESDAY, LocalTime.of(9, 0)));
            assertThat(slot.localEnd(MAURITIUS)).isEqualTo(LocalDateTime.of(TUESDAY, LocalTime.of(10, 30)));
        }
    }
}

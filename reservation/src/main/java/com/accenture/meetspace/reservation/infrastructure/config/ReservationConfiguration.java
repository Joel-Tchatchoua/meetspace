package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ReservationProperties.class)
public class ReservationConfiguration {

    @Bean
    BookingPolicy bookingPolicy(ReservationProperties properties) {
        return properties.booking().policy();
    }

    @Bean
    CheckInPolicy checkInPolicy(ReservationProperties properties) {
        return properties.checkIn().policy();
    }
}

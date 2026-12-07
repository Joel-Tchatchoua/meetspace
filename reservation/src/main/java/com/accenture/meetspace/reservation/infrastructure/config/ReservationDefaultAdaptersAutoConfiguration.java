package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.room.UnavailableRoomCatalog;
import com.accenture.meetspace.reservation.infrastructure.adapters.out.user.UnavailableUserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class ReservationDefaultAdaptersAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RoomCatalog roomCatalog() {
        return new UnavailableRoomCatalog();
    }

    @Bean
    @ConditionalOnMissingBean
    UserDirectory userDirectory() {
        return new UnavailableUserDirectory();
    }
}

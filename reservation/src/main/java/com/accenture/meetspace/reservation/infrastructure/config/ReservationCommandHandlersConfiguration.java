package com.accenture.meetspace.reservation.infrastructure.config;

import com.accenture.meetspace.bootstrap.application.command.CommandHandlerRegistration;
import com.accenture.meetspace.bootstrap.domain.DomainEventPublisher;
import com.accenture.meetspace.reservation.application.port.out.repository.ReservationRepository;
import com.accenture.meetspace.reservation.application.port.out.room.RoomCatalog;
import com.accenture.meetspace.reservation.application.port.out.user.UserDirectory;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.book.BookReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.cancel.CancelReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommand;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.checkin.CheckInResponse;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.reschedule.RescheduleReservationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.respond.RespondToInvitationResponse;
import com.accenture.meetspace.reservation.application.usecases.command.shared.AvailabilityLookup;
import com.accenture.meetspace.reservation.application.usecases.command.shared.InviteeResolver;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationCommand;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationCommandHandler;
import com.accenture.meetspace.reservation.application.usecases.command.transfer.TransferReservationResponse;
import com.accenture.meetspace.reservation.domain.vo.BookingPolicy;
import com.accenture.meetspace.reservation.domain.vo.CheckInPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ReservationCommandHandlersConfiguration {

    @Bean
    InviteeResolver inviteeResolver(UserDirectory userDirectory) {
        return new InviteeResolver(userDirectory);
    }

    @Bean
    AvailabilityLookup availabilityLookup(ReservationRepository reservationRepository) {
        return new AvailabilityLookup(reservationRepository);
    }

    @Bean
    CommandHandlerRegistration<BookReservationCommand, BookReservationResponse> bookReservation(
            RoomCatalog roomCatalog, InviteeResolver inviteeResolver, AvailabilityLookup availabilityLookup,
            ReservationRepository reservationRepository, DomainEventPublisher eventPublisher, BookingPolicy policy,
            Clock clock) {
        return new CommandHandlerRegistration<>(BookReservationCommand.class,
                new BookReservationCommandHandler(roomCatalog, inviteeResolver, availabilityLookup,
                        reservationRepository, eventPublisher, policy, clock));
    }

    @Bean
    CommandHandlerRegistration<RescheduleReservationCommand, RescheduleReservationResponse> rescheduleReservation(
            ReservationRepository reservationRepository, RoomCatalog roomCatalog, InviteeResolver inviteeResolver,
            AvailabilityLookup availabilityLookup, DomainEventPublisher eventPublisher, BookingPolicy policy,
            Clock clock) {
        return new CommandHandlerRegistration<>(RescheduleReservationCommand.class,
                new RescheduleReservationCommandHandler(reservationRepository, roomCatalog, inviteeResolver,
                        availabilityLookup, eventPublisher, policy, clock));
    }

    @Bean
    CommandHandlerRegistration<CancelReservationCommand, CancelReservationResponse> cancelReservation(
            ReservationRepository reservationRepository, DomainEventPublisher eventPublisher, Clock clock) {
        return new CommandHandlerRegistration<>(CancelReservationCommand.class,
                new CancelReservationCommandHandler(reservationRepository, eventPublisher, clock));
    }

    @Bean
    CommandHandlerRegistration<TransferReservationCommand, TransferReservationResponse> transferReservation(
            ReservationRepository reservationRepository, RoomCatalog roomCatalog, InviteeResolver inviteeResolver,
            AvailabilityLookup availabilityLookup, DomainEventPublisher eventPublisher, BookingPolicy policy,
            Clock clock) {
        return new CommandHandlerRegistration<>(TransferReservationCommand.class,
                new TransferReservationCommandHandler(reservationRepository, roomCatalog, inviteeResolver,
                        availabilityLookup, eventPublisher, policy, clock));
    }

    @Bean
    CommandHandlerRegistration<CheckInCommand, CheckInResponse> checkIn(
            ReservationRepository reservationRepository, CheckInPolicy policy, Clock clock) {
        return new CommandHandlerRegistration<>(CheckInCommand.class,
                new CheckInCommandHandler(reservationRepository, policy, clock));
    }

    @Bean
    CommandHandlerRegistration<RespondToInvitationCommand, RespondToInvitationResponse> respondToInvitation(
            ReservationRepository reservationRepository, Clock clock) {
        return new CommandHandlerRegistration<>(RespondToInvitationCommand.class,
                new RespondToInvitationCommandHandler(reservationRepository, clock));
    }
}

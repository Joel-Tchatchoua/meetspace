package com.accenture.meetspace.reservation.infrastructure.adapters.in.rest.exceptions;

import com.accenture.meetspace.bootstrap.infrastructure.web.exceptions.ProblemDetailsExceptionHandler;
import com.accenture.meetspace.reservation.domain.exceptions.ReservationAccessDeniedException;
import com.accenture.meetspace.reservation.domain.exceptions.ServiceUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Clock;

@RestControllerAdvice(basePackages = "com.accenture.meetspace.reservation")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ReservationExceptionHandler extends ProblemDetailsExceptionHandler {

    public ReservationExceptionHandler(Clock clock) {
        super(clock);
    }

    @Override
    protected String service() {
        return "reservation";
    }

    @ExceptionHandler(ReservationAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleReservationAccessDenied(ReservationAccessDeniedException exception,
                                                                       HttpServletRequest request) {
        return respond(problem(HttpStatus.FORBIDDEN, "Access denied", exception.code(), exception.getMessage(),
                request.getRequestURI()));
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleServiceUnavailable(ServiceUnavailableException exception,
                                                                  HttpServletRequest request) {
        return respond(problem(HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", exception.code(),
                exception.getMessage(), request.getRequestURI()));
    }
}

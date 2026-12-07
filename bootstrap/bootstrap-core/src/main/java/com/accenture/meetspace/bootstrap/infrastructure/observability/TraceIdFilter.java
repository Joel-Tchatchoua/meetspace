package com.accenture.meetspace.bootstrap.infrastructure.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class TraceIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Trace-Id";
    public static final String ATTRIBUTE = TraceIdFilter.class.getName() + ".traceId";

    private final TraceContextPropagation propagation;

    TraceIdFilter(TraceContextPropagation propagation) {
        this.propagation = propagation;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        propagation.currentTraceId().ifPresent(traceId -> {
            request.setAttribute(ATTRIBUTE, traceId);
            response.setHeader(HEADER, traceId);
        });
        chain.doFilter(request, response);
    }
}

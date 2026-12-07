package com.accenture.meetspace.reservation.e2e;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.reservation.units.stubs.InMemoryUserDirectory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

class DirectoryAuthenticatedUserFilter extends OncePerRequestFilter {

    private final InMemoryUserDirectory directory;

    DirectoryAuthenticatedUserFilter(InMemoryUserDirectory directory) {
        this.directory = directory;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            directory.idOf(token.getName())
                    .ifPresent(userId -> request.setAttribute(AuthenticatedUser.ID_ATTRIBUTE, userId));
        }
        chain.doFilter(request, response);
    }
}

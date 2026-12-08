package com.accenture.meetspace.bootstrap.infrastructure.users;

import com.accenture.meetspace.bootstrap.infrastructure.web.security.AuthenticatedUser;
import com.accenture.meetspace.bootstrap.infrastructure.web.security.ProblemDetailsWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class ProjectedUserFilter extends OncePerRequestFilter {

    private final KnownUsers knownUsers;
    private final ProblemDetailsWriter problemDetailsWriter;

    public ProjectedUserFilter(KnownUsers knownUsers, ProblemDetailsWriter problemDetailsWriter) {
        this.knownUsers = knownUsers;
        this.problemDetailsWriter = problemDetailsWriter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && !AuthenticatedUser.isService(token)) {
            var username = token.getName();
            var user = knownUsers.findByUsername(username);
            if (user.isEmpty()) {
                problemDetailsWriter.write(request, response, HttpStatus.FORBIDDEN, "Profile not found",
                        "PROFILE_NOT_FOUND", "No profile exists for " + username);
                return;
            }
            if (!user.get().active()) {
                problemDetailsWriter.write(request, response, HttpStatus.FORBIDDEN, "Account disabled",
                        "ACCOUNT_DISABLED", "The account of " + username + " is disabled");
                return;
            }
            request.setAttribute(AuthenticatedUser.ID_ATTRIBUTE, user.get().id());
        }
        chain.doFilter(request, response);
    }
}

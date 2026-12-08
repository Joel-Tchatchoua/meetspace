package com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUserByUsernameQuery;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.UserIdentity;
import com.accenture.meetspace.user.profile.domain.exceptions.UserNotFoundException;
import com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.api.FindUserByUsernameApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FindUserByUsernameAction implements FindUserByUsernameApi {

    private final QueryBus queryBus;

    public FindUserByUsernameAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<UserIdentity> findUserByUsername(String username) {
        return ResponseEntity.ok(queryBus.ask(new FindUserByUsernameQuery(username))
                .orElseThrow(() -> new UserNotFoundException(username)));
    }
}

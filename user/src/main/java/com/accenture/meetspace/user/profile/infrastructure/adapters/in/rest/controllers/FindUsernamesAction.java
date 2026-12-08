package com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.controllers;

import com.accenture.meetspace.bootstrap.application.query.QueryBus;
import com.accenture.meetspace.user.profile.application.usecases.query.identity.FindUsernamesQuery;
import com.accenture.meetspace.user.profile.infrastructure.adapters.in.rest.api.FindUsernamesApi;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
public class FindUsernamesAction implements FindUsernamesApi {

    private final QueryBus queryBus;

    public FindUsernamesAction(QueryBus queryBus) {
        this.queryBus = queryBus;
    }

    @Override
    public ResponseEntity<Map<UUID, String>> findUsernames(Set<UUID> ids) {
        return ResponseEntity.ok(queryBus.ask(new FindUsernamesQuery(ids)));
    }
}

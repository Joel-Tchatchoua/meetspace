package com.accenture.meetspace.reservation.application.usecases.query.reservation.shared;

import java.util.UUID;

public record BookedSiteView(UUID id, String name, String timeZone) {
}

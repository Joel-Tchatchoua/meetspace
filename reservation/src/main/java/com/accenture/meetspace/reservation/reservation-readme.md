# Module Reservation — Guideline

Référence des règles du module `reservation`, tirées du cahier des charges (`README.md`) et des choix d'architecture du projet. L'infrastructure partagée (bus, outbox, consommation d'événements) est décrite dans `bootstrap/bootstrap-readme.md`.

## 1. Responsabilité

Le module `reservation` gère :

- les **réservations** d'une salle par un organisateur, sur un créneau ;
- les **invitations** et les réponses des invités ;
- le **check-in**, la **libération** des réservations sans check-in (no-show) et la **clôture** des réunions terminées ;
- le **transfert** d'une réservation à un autre organisateur ;
- l'**occupation des salles** (`room_occupancy`), tenue dans la même transaction que la réservation.

Il ne connaît les salles et les utilisateurs que par des ports (`RoomCatalog`, `UserDirectory`) et ne stocke que leurs identifiants, sans clé étrangère vers les autres modules. Il **publie** un événement à chaque transition (§6) et **consomme** `user.deactivated` (§7).

## 2. Modèle du domaine

### 2.1 Reservation (agrégat)

| Attribut | Règle |
|---|---|
| Identifiant | `ReservationId` (UUID), fourni par l'appelant |
| Organisateur | UUID d'un utilisateur ; change seulement par transfert |
| Salle réservée | `BookedRoom` : copie figée du code et du nom de la salle, du nom et du fuseau du site, prise à la réservation. Elle ne change jamais, même si la salle est renommée |
| Créneau | `TimeSlot` en UTC, calculé à partir de la date et des heures locales du site ; granularité de 15 minutes |
| Titre, description | Titre obligatoire (200 caractères), description optionnelle (1000) |
| Invités externes | Nombre ≥ 0, compté dans la capacité |
| Statut | `ReservationStatus` (§3) |
| Annulation | `Cancellation(cancelledBy, reason)` : qui a annulé, raison optionnelle (500 caractères) |
| Check-in | `CheckIn(checkedInBy, at)` |

L'agrégat expose des méthodes d'intention (`book`, `reschedule`, `cancelByOrganizer`, `cancelByAdministrator`, `transferTo`, `checkIn`, `respond`, `releaseAsNoShow`, `complete`) et enregistre ses événements de domaine (`AggregateRoot`). Son état se lit par un record `Snapshot`, il n'a pas de getters.

### 2.2 Attendee

Un invité, identifié par son UUID d'utilisateur, avec une réponse `INVITED`, `ACCEPTED` ou `DECLINED`. Un utilisateur n'apparaît qu'une fois par réservation. Quand le créneau change, toutes les réponses repassent à `INVITED`.

### 2.3 Occupation (room_occupancy)

- Une ligne par **quart d'heure** occupé, pour les réservations `CONFIRMED` et `CHECKED_IN`.
- Un index unique partiel (`room_id`, `slot_start`, lignes non supprimées) rend **impossible** une double réservation de la même salle, même entre deux transactions concurrentes. La violation de cet index devient `409 ROOM_SLOT_TAKEN`.
- Une annulation, un no-show ou une clôture libère les quarts d'heure (soft delete).
- C'est la **seule autorité** contre la double réservation. La projection `room_bookings` du module `room` est cohérente à terme et sert uniquement à l'affichage.

## 3. Cycle de vie

```
             check-in                 fin du créneau (job)
CONFIRMED ──────────────▶ CHECKED_IN ──────────────────────▶ COMPLETED
    │
    ├── annulation ─────▶ CANCELLED
    └── pas de check-in 15 min après le début (job) ─▶ NO_SHOW
```

| Action | Qui | Conditions |
|---|---|---|
| Replanifier, modifier | Organisateur | `CONFIRMED`, pas encore commencée ; toutes les règles de réservation s'appliquent à nouveau |
| Annuler | Organisateur ou admin | `CONFIRMED` |
| Transférer | Organisateur | `CONFIRMED` ; le nouvel organisateur existe, est actif, libre sur le créneau et sous son quota ; la capacité tient compte de l'ancien organisateur, qui devient invité ayant accepté |
| Check-in | Organisateur ou invité ayant accepté | `CONFIRMED`, de 10 min avant à 15 min après le début |
| Répondre | Invité | `CONFIRMED`, avant la fin |
| No-show | Job | `CONFIRMED`, fenêtre de check-in fermée |
| Clôture | Job | `CHECKED_IN`, créneau terminé |

Une réservation que l'appelant ne peut pas voir (ni organisateur, ni invité, ni admin) répond `404`, jamais `403`, pour ne pas révéler son existence.

## 4. Règles de réservation

Vérifiées **dans cet ordre** à la réservation et à la replanification ; la première qui échoue arrête tout. La règle 1 est vérifiée par le handler, la 2 par `TimeSlot`, les suivantes par `BookingRules` :

| # | Règle | Code |
|---|---|---|
| 1 | La salle existe | `404 ROOM_NOT_FOUND` |
| 2 | La fin est après le début | `400 INVALID_TIME_SLOT` |
| 3 | Le début est dans le futur | `409 START_IN_PAST` |
| 4 | Durée entre 15 min et 4 h | `409 INVALID_DURATION` |
| 5 | Jour ouvré (lundi à vendredi) | `409 NON_WORKING_DAY` |
| 6 | Entre 08:00 et 19:00, heure du site | `409 OUTSIDE_BUSINESS_HOURS` |
| 7 | La salle est `ACTIVE` | `409 ROOM_NOT_ACTIVE` |
| 8 | Organisateur + invités + externes ≤ capacité | `409 CAPACITY_EXCEEDED` |
| 9 | Chaque invité existe | `404 INVITEE_NOT_FOUND` |
| 10 | Chaque invité est actif | `409 INVITEE_INACTIVE` |
| 11 | L'organisateur ne s'invite pas | `409 ORGANIZER_INVITED` |
| 12 | La salle est libre | `409 ROOM_SLOT_TAKEN` |
| 13 | L'organisateur n'a pas d'autre réunion (organisée ou acceptée) sur le créneau | `409 ORGANIZER_BUSY` |
| 14 | L'organisateur a moins de 4 réservations ce jour-là | `409 DAILY_QUOTA_EXCEEDED` |

Les seuils sont configurables sous `meetspace.reservation.booking.*` et `meetspace.reservation.check-in.*`.

## 5. API et sécurité

Toutes les routes agissent pour une personne et exigent un token `EMPLOYEE` ou `ADMIN` (`@PreAuthorize`) ; un token de service reçoit `403 ACCESS_DENIED`. L'identité de l'appelant arrive comme UUID de profil (`AuthenticatedUser.ID_ATTRIBUTE`, posé par le module `user` dans le monolithe, par la projection `known_users` du socle dans reservation-service). Les droits fins (organisateur, invité) sont vérifiés par le domaine.

| Méthode et route | Accès | Effet |
|---|---|---|
| `POST /api/v1/reservations` | Connecté | Réserve ; `201` + `Location` |
| `GET /api/v1/reservations` | Connecté | Mes réservations organisées ; filtres `status`, `from`, `to` |
| `GET /api/v1/reservations/invitations` | Connecté | Mes invitations ; filtres `response`, `status`, `from`, `to` |
| `GET /api/v1/reservations/{id}` | Organisateur, invité, admin | Détail ; `404` pour les autres |
| `PUT /api/v1/reservations/{id}` | Organisateur | Replanifie ou modifie titre, description, invités ; la salle ne change pas |
| `DELETE /api/v1/reservations/{id}` | Organisateur ou admin | Annule ; corps JSON optionnel `{ "reason": … }` |
| `POST /api/v1/reservations/{id}/transfer` | Organisateur | Transfère à un autre utilisateur |
| `POST /api/v1/reservations/{id}/check-in` | Organisateur ou invité ayant accepté | Check-in |
| `POST /api/v1/reservations/{id}/attendees/me/response` | Invité | Accepte ou refuse |
| `GET /api/v1/admin/reservations` | Admin | Toutes les réservations ; filtres site, salle, statut, dates |

- Les écritures renvoient la `ReservationView` complète.
- `from` et `to` sont des instants ISO-8601 ; le filtre retient les réservations qui **chevauchent** la période.
- Les listes sont paginées (`page`, `size`, `sort`), avec une liste blanche de colonnes de tri et un critère de départage sur l'identifiant.
- Les heures sont rendues à la fois en UTC et dans le fuseau du site (`LocalizedInstant`).

### Erreurs

Format **Problem Details (RFC 9457)**, avec `code` et `service`.

| Exception | HTTP |
|---|---|
| `NotFoundException` (réservation, salle, invité, nouvel organisateur) | `404` |
| `BusinessRuleViolationException` (règles du §4, transitions interdites) | `409` |
| `ReservationAccessDeniedException` (`NOT_ORGANIZER`, `NOT_INVITEE`, `CHECK_IN_NOT_ALLOWED`) | `403` |
| `ConcurrentUpdateException` (verrouillage optimiste) | `409 CONCURRENT_UPDATE` |
| `ServiceUnavailableException` (`ROOM_SERVICE_UNAVAILABLE`, `USER_SERVICE_UNAVAILABLE`) | `503` |

## 6. Événements publiés

Chaque transition enregistre un événement de domaine ; le handler le publie par `DomainEventPublisher`, qui l'écrit dans l'**outbox** dans la même transaction. Un `IntegrationEventTranslator` par événement fixe le contrat externe (`entity_type = reservation`, version 1). Le relais l'envoie ensuite sur l'exchange `meetspace.events`, routing key = type.

| Type | Payload v1 |
|---|---|
| `reservation.created` | `reservationId`, `organizerId`, `roomId`, `start`, `end` |
| `reservation.rescheduled` | `reservationId`, `roomId`, `start`, `end` (seulement si le créneau change) |
| `reservation.cancelled` | `reservationId`, `roomId`, `start`, `end`, `cancelledBy` |
| `reservation.transferred` | `reservationId`, `roomId`, `start`, `end`, `previousOrganizerId`, `newOrganizerId` |
| `reservation.released` | `reservationId`, `roomId`, `start`, `end` |
| `reservation.completed` | `reservationId`, `roomId`, `start`, `end` |

Le check-in et les réponses aux invitations ne publient rien : ils ne changent ni la salle ni le créneau.

Consommateurs connus : le module `room` lit les 6 types sur sa queue `room.reservation-events` et en tient une projection des créneaux (`room_bookings`) pour ses disponibilités et son planning. Il ne lit que `reservationId`, `roomId`, `start` et `end`, et s'appuie sur l'en-tête `sequence` pour ignorer un événement en retard. Tout changement de ces champs est donc un changement de contrat (nouvelle `schema_version`).

## 7. Événement consommé : `user.deactivated`

Quand un administrateur désactive un utilisateur, le module `user` publie `user.deactivated` (`userId`, `username`, `deactivatedBy` ; les champs inconnus sont ignorés). Le module `reservation` :

1. le reçoit sur sa queue `reservation.user-deactivated` (consommateur unique actif, donc ordre préservé) ;
2. `UserDeactivatedHandler` envoie `CancelUpcomingReservationsCommand(organizerId, administratorId)` sur le bus ;
3. chaque réservation `CONFIRMED` de cet organisateur **pas encore commencée** est annulée par l'administrateur, raison « Organizer deactivated », et publie `reservation.cancelled`.

Garanties, fournies par `bootstrap-core` :

- **Idempotence** : l'inbox (`processed_events`) enregistre l'événement dans la même transaction que les annulations ; une redélivrance est ignorée.
- **Retries** : un échec transitoire est retenté 3 fois avec backoff, puis le message part dans `reservation.user-deactivated.dlq`.
- **Messages illisibles** (pas d'identifiant, version inconnue, JSON invalide, champ manquant) : DLQ directement, sans retry.

Non traité, par choix : les réunions déjà commencées (le check-in et le no-show s'en chargent), les invitations reçues par l'utilisateur désactivé (elles restent telles quelles).

La consommation se coupe avec `meetspace.reservation.listeners.enabled=false` (c'est le cas dans le profil `test`).

## 8. Jobs

`ReservationTransitionJob`, par lots (`meetspace.reservation.jobs.batch-size`, 500 par défaut), une commande et une transaction par réservation :

| Job | Cron par défaut | Effet |
|---|---|---|
| No-show | `0 * * * * *` | `CONFIRMED` sans check-in, fenêtre fermée → `NO_SHOW`, salle libérée, `reservation.released` |
| Clôture | `30 * * * * *` | `CHECKED_IN` terminée → `COMPLETED`, salle libérée, `reservation.completed` |

Un conflit avec une action utilisateur concurrente (par exemple un check-in au même moment) est résolu par le verrouillage optimiste : une seule des deux transitions gagne. Le job journalise la réservation ignorée et la réévalue au passage suivant ; une erreur technique est, elle aussi, retentée au passage suivant. Désactivables avec `meetspace.reservation.jobs.enabled=false`.

## 9. Instants et fuseaux

- Hibernate écrit un `Instant` comme une date-heure UTC. Les lectures JDBC des queries lisent donc avec `getTimestamp(col, Calendar UTC)` et lient les paramètres avec `LocalDateTime.ofInstant(instant, UTC)`.
- Ce choix est vérifié en lançant les tests avec un fuseau JVM différent (`-Duser.timezone=Asia/Dubai`).
- Les règles de jour ouvré et d'horaires utilisent le fuseau du site copié dans la réservation.

## 10. Architecture du module

```
reservation
├── domain
│   ├── entities          Reservation (agrégat), Attendee, BookingRules
│   ├── vo                ReservationId, TimeSlot, BookedRoom, RoomDetails, Invitee, MeetingDetails,
│   │                     Availability, RoomAgenda, OrganizerAgenda, BookingPolicy, CheckInPolicy,
│   │                     Cancellation, CheckIn, AttendeeId
│   ├── enums             ReservationStatus, AttendeeResponse
│   ├── events            ReservationCreated, …Rescheduled, …Cancelled, …Transferred, …Released, …Completed
│   └── exceptions        une exception par règle, avec son code
├── application
│   ├── port/out
│   │   ├── repository    ReservationRepository
│   │   ├── room          RoomCatalog
│   │   └── user          UserDirectory
│   └── usecases
│       ├── command       un package par intention (commande + handler + réponse)
│       │   ├── book, reschedule, cancel, transfer, checkin, respond
│       │   ├── release, complete             (jobs)
│       │   ├── cancelupcoming                (user.deactivated)
│       │   └── shared                        InviteeResolver, AvailabilityLookup, MeetingPreconditions
│       └── query
│           ├── reservation
│           │   ├── get          GetReservation, ReservationView, AttendeeView
│           │   ├── mine         ListMyReservations
│           │   ├── invitations  ListMyInvitations, InvitationSummary
│           │   ├── all          ListAllReservations (admin)
│           │   └── shared       ReservationRows, ReservationSummary, Period, LocalizedInstant, …
│           └── candidates
│               ├── noshow       FindNoShowCandidates
│               └── completion   FindCompletionCandidates
└── infrastructure
    ├── config            handlers déclarés auprès des bus, jobs, souscription aux événements,
    │                     adaptateurs par défaut (auto-configuration)
    └── adapters
        ├── in/rest       api (XxxApi), controllers (XxxAction), requests, exceptions
        ├── in/scheduling ReservationTransitionJob
        ├── in/messaging  UserDeactivatedHandler
        ├── out/persistence models, repositories (Spring Data + JpaReservationRepository), mappers
        ├── out/messaging un IntegrationEventTranslator par événement publié
        ├── out/room      UnavailableRoomCatalog
        └── out/user      UnavailableUserDirectory
```

- **Écriture** : un cas d'usage = une commande + un handler qui orchestre (charge l'agrégat, appelle une méthode d'intention, sauve, publie les événements). Les règles vivent dans le domaine.
- **Lecture** : les queries passent par le `QueryBus` et lisent en SQL (`NamedParameterJdbcTemplate`), sans passer par l'agrégat.
- **Verrouillage** : `findById` charge l'agrégat avec `OPTIMISTIC_FORCE_INCREMENT`, ce qui sérialise toutes les écritures sur une même réservation.

### Ports et adaptateurs

| Port | Dans le monolithe | Module seul |
|---|---|---|
| `ReservationRepository` | MySQL | MySQL |
| `RoomCatalog` | `RoomReservationCatalog` (bootstrap-app), via `GetRoomQuery` du module `room` ; `HttpRoomCatalog` (reservation-app), via `GET /rooms/{id}` de room-service | `UnavailableRoomCatalog` → `503` |
| `UserDirectory` | `UserProfileDirectory` (bootstrap-app), via `FindUserByUsernameQuery` et `FindUsernamesQuery` du module `user` ; `HttpUserDirectory` (reservation-app), via les endpoints internes de user-service | `UnavailableUserDirectory` → `503` |

Les adaptateurs par défaut sont en `@ConditionalOnMissingBean` (`ReservationDefaultAdaptersAutoConfiguration`) : un vrai adaptateur les remplace sans autre changement. En service, `reservation-app` les remplace par des clients HTTP avec jeton de service et rejeu (`bootstrap-readme` §6).

## 11. Tests

| Niveau | Contenu |
|---|---|
| Unitaires (`units`) | Un test par cas d'usage, sur des stubs en mémoire (`InMemoryReservationRepository`, `InMemoryRoomCatalog`, `InMemoryUserDirectory`, `MutableClock`) ; traducteurs d'événements |
| Intégration (`integration`) | `JpaReservationRepository` sur MySQL (occupation, concurrence), queries SQL, jobs, outbox (publisher, relay, sender RabbitMQ), inbox et `InboundEventListener`, consommation de `user.deactivated` sur RabbitMQ réel (doublon, retry, DLQ, messages illisibles) |
| E2E (`e2e`) | Une classe par endpoint, plus la sécurité ; `DirectoryAuthenticatedUserFilter` remplace le filtre du module `user` |

Le monolithe (`bootstrap-app`) teste en plus les adaptateurs réels et le flux complet : `PATCH /users/{id}/status` → outbox → RabbitMQ → annulation des réservations à venir.

## 12. Décisions prises

- L'occupation des salles est tenue par `reservation`, dans la même transaction que la réservation, et non par `room` à partir d'événements : c'est la seule façon de garantir l'absence de double réservation sans fenêtre de cohérence à terme.
- Les identifiants sont des UUID générés par l'appelant ; les références vers les autres modules sont des UUID simples.
- L'appelant est un UUID ; l'autorisation fine passe par des méthodes d'intention du domaine (`cancelByOrganizer`, `cancelByAdministrator`), le rôle admin par `@PreAuthorize`.
- Une réservation invisible pour l'appelant répond `404`.
- La désactivation d'un organisateur annule ses réservations de façon **asynchrone** ; il peut donc s'écouler quelques secondes entre le `200` du `PATCH` et les annulations.

## 13. Points ouverts

- Un événement en DLQ n'est rejoué par personne : il faut une procédure (ou un outil) pour l'inspecter et le republier.
- Les invitations d'un utilisateur désactivé restent en place ; le cahier des charges ne dit rien.
- Les réservations déjà commencées d'un organisateur désactivé suivent leur cours normal.

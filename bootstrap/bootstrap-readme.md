# Bootstrap — Socle commun

Référence de ce que les modules partagent : bus, transactions, erreurs, sécurité, messagerie et outillage de test. Les règles métier vivent dans les modules (`room-readme.md`, `user-readme.md`, `reservation-readme.md`).

## 1. Découpage

| Module Maven | Rôle |
|---|---|
| `bootstrap-core` | Abstractions du domaine et de l'application, bus, erreurs, sécurité, outbox, consommation d'événements. Chargé par auto-configuration (`BootstrapAutoConfiguration`) |
| `bootstrap-test` | Outillage de test partagé : annotations `@E2ETest` et `@JpaIntegrationTest`, nettoyage de la base, JWT de test, broker RabbitMQ de test, profil `test` |
| `bootstrap-app` | Le monolithe : assemble `room`, `user` et `reservation`, et porte les adaptateurs qui relient leurs ports entre eux |
| `room-app`, `reservation-app`, `user-app` | Un service par module : assemble ce seul module, sa base, et les clients HTTP vers les autres services (§6) |

Règle de dépendance : un module métier ne dépend que de `bootstrap-core` (et de `bootstrap-test` en test). Seul `bootstrap-app` connaît plusieurs modules ; un assemblage de service n'en connaît qu'un.

Un assemblage range sa configuration dans `src/main/resources/config/application.yaml`, qui complète celle du socle sans la masquer. La base, l'utilisateur MySQL et le port viennent de l'environnement (`MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `SERVER_PORT`).

## 2. Domaine et application

- `AggregateRoot` enregistre des `DomainEvent` ; le handler les récupère avec `pullDomainEvents()` et les publie par `DomainEventPublisher`.
- Exceptions du domaine, avec un code lisible par une machine : `NotFoundException` (404), `BusinessRuleViolationException` (409), `DomainValidationException` (400), et `DomainException` pour le reste.
- `Command<R>` / `CommandHandler` / `CommandBus`, `Query<R>` / `QueryHandler` / `QueryBus`. Un module enregistre ses handlers par des beans `CommandHandlerRegistration` et `QueryHandlerRegistration`.
- `CommandPreconditions` et `InvalidCommandException` / `InvalidQueryException` valident les commandes et les queries dès leur construction (400).

### Transactions

| Bus | Transaction | Traductions |
|---|---|---|
| `CommandHandlerBus` | Une transaction par commande (`REQUIRED` : rejoint une transaction déjà ouverte, par exemple celle de l'inbox) | Verrouillage optimiste → `ConcurrentUpdateException` (409) ; autre erreur d'accès aux données → `TransactionalException` (500) |
| `QueryHandlerBus` | Transaction en lecture seule | Tri sur une colonne hors liste blanche → `InvalidQueryException` (400) |

### Pagination

`PaginatedQuery`, `Pagination` (`page`, `size`, `sort`, résolus depuis la requête HTTP) et `PageResponse`. Chaque query déclare ses colonnes triables ; `orderBy(tieBreaker)` ajoute toujours un critère de départage pour un ordre stable.

## 3. Web et sécurité

- Erreurs au format **Problem Details (RFC 9457)** : `ProblemDetailsExceptionHandler` fait la traduction générique ; chaque module l'étend pour ses propres exceptions et y met son nom de service. Un paramètre de requête obligatoire absent donne `400 INVALID_REQUEST` avec `errors: [{field: <paramètre>, message: "is required"}]`.
- Les rôles sont lus dans `realm_access.roles` du JWT Keycloak, le nom d'utilisateur dans `preferred_username`.
- `AuthenticatedUser.ID_ATTRIBUTE` : attribut de requête où le filtre d'authentification range l'identifiant du profil de l'appelant ; les autres modules le lisent avec `@RequestAttribute` et ne connaissent jamais Keycloak. Le filtre est `AuthenticatedUserFilter` (module `user`) dans le monolithe et dans user-service, `ProjectedUserFilter` (§10) dans room-service et reservation-service.
- Un token de service (rôle `SERVICE`, `AuthenticatedUser.isService`) passe les deux filtres sans profil et sans identifiant. Un endpoint qui agit pour une personne exige donc `hasAnyRole('EMPLOYEE', 'ADMIN')` plutôt que `isAuthenticated()`.
- Les API sont versionnées par chemin (`/api/v1/...`).

## 4. Publier un événement : l'outbox

```
handler ──publish──▶ OutboxDomainEventPublisher ──(même transaction)──▶ outbox_events
                                                                           │
                         OutboxRelay (toutes les secondes) ◀────────────────┘
                                │
                                ▼
            exchange topic meetspace.events, routing key = type de l'événement
```

1. `OutboxDomainEventPublisher` exige une transaction ouverte (`Propagation.MANDATORY`) : un événement ne peut pas être publié hors de la transaction qui change l'état.
2. Un `IntegrationEventTranslator` par événement de domaine fixe le **contrat externe** : type, version de schéma, type et identifiant d'entité, payload. Le domaine peut évoluer sans casser les consommateurs.
3. `OutboxRelay` verrouille les événements en attente (`for update skip locked`), **un seul par entité à la fois et dans l'ordre** : un événement n'est envoyé que si tous les précédents de la même entité sont publiés. Plusieurs instances peuvent tourner en parallèle.
4. `RabbitOutboxMessageSender` attend la **confirmation du broker** (publisher confirms + mandatory). Broker injoignable : le relais s'arrête et reprend au passage suivant. Refus : la tentative est comptée ; après `max-attempts` (10), l'événement est **parqué** et bloque son entité, ce qui est journalisé en `ERROR`.
5. `OutboxPurger` supprime chaque nuit les événements publiés depuis plus de 7 jours.

Message AMQP : `messageId` = identifiant de l'événement, `type` = type de l'événement, corps JSON, en-têtes `entity_id`, `entity_type`, `sequence`, `schema_version` et `traceparent` (§9), livraison persistante.

Réglages sous `meetspace.outbox.*` ; `meetspace.outbox.relay.enabled=false` coupe le relais et la purge.

## 5. Consommer un événement

Un module déclare une souscription : une queue et **un ou plusieurs handlers**, un par type d'événement ; `bootstrap-core` fait le reste.

```java
@Bean
EventSubscription userDeactivatedSubscription(CommandBus commandBus) {
    return new EventSubscription("reservation.user-deactivated", new UserDeactivatedHandler(commandBus));
}

public class UserDeactivatedHandler extends InboundEventHandler<UserDeactivated> {
    UserDeactivatedHandler(CommandBus commandBus) { super("user.deactivated", 1, UserDeactivated.class); … }
    protected void validate(UserDeactivated event) { … throw unreadable("…"); }
    protected void handle(InboundEvent<UserDeactivated> event) { commandBus.dispatch(…); }
}
```

`InboundEvent<P>(eventId, sequence, payload)` donne au handler la séquence outbox de l'émetteur, pour ignorer un événement plus ancien que le dernier appliqué (c'est ce que fait la projection `room_bookings` du module `room`). Une souscription à plusieurs types (`room.reservation-events` reçoit les 6 types `reservation.*`) garde leur ordre relatif, puisqu'ils passent par une seule queue ; deux handlers d'une même souscription ne peuvent pas traiter le même type.

### Topologie déclarée par `EventConsumersConfiguration`

| Élément | Nom | Propriétés |
|---|---|---|
| Queue | `<queue>` | Durable, **un seul consommateur actif** (`x-single-active-consumer`), dead-letter vers le DLX avec la routing key `<queue>` |
| Binding | `meetspace.events` → `<queue>` | Un binding par handler, routing key = type de l'événement |
| Dead-letter exchange | `meetspace.events.dlx` | Direct, durable, partagé par toutes les souscriptions |
| DLQ | `<queue>.dlq` | Durable, liée au DLX avec la routing key `<queue>` |

Un container par souscription, prefetch 1, démarré en dernier et arrêté en premier (`SmartLifecycle`). Deux souscriptions sur la même queue font échouer le démarrage.

### Traitement d'un message (`InboundEventListener`)

1. **Lecture de l'enveloppe** : la routing key choisit le handler (type inconnu de la souscription = illisible), `messageId` présent et UUID, `sequence` présent et numérique, `schema_version` = version attendue, payload JSON non vide, puis `validate` du handler. Tout échec lève `UnreadableEventException` : le message part **directement** en DLQ, sans retry.
2. **Inbox** : `Inbox.consumeOnce(eventId, queue, handle)` insère `(event_id, consumer)` dans `processed_events` et appelle le handler **dans la même transaction**. Une clé déjà présente signifie « déjà traité » : le message est acquitté sans rien faire. Si le handler échoue, la transaction est annulée avec la ligne d'inbox, et le message peut être retraité.
3. **Retries** : toute autre exception est retentée `max-retries` fois (3) avec un backoff exponentiel (1 s, ×2, plafonné à 10 s), puis le message est rejeté vers la DLQ.

Réglages sous `meetspace.messaging.consumers.*` (`max-retries`, `retry-delay`, `max-retry-delay`, `dead-letter-exchange`). Chaque module garde un interrupteur pour ses souscriptions (par exemple `meetspace.reservation.listeners.enabled`).

### Garanties de bout en bout

- **Au moins une fois** côté relais (un crash entre l'envoi et le marquage renvoie l'événement), **exactement un effet** côté consommateur grâce à l'inbox.
- **Ordre** par entité côté relais ; un seul consommateur actif par queue côté réception.
- Un message en DLQ n'est rejoué par personne : il faut l'inspecter et le republier à la main.

## 6. Relier deux modules dans le monolithe

Un module exprime son besoin par un port (`application/port/out`) et fournit un adaptateur par défaut `Unavailable…` (503) en `@ConditionalOnMissingBean`, déclaré dans une auto-configuration. `bootstrap-app` le remplace par un adaptateur réel qui interroge l'autre module **par son `QueryBus`**, jamais par ses classes internes :

| Port | Module | Adaptateur dans `bootstrap-app` | Query appelée |
|---|---|---|---|
| `SiteCatalog` | `user` | `RoomSiteCatalog` | `GetSiteQuery` (room) |
| `RoomCatalog` | `reservation` | `RoomReservationCatalog` | `GetRoomQuery` (room) |
| `UserDirectory` | `reservation` | `UserProfileDirectory` | `FindUserByUsernameQuery`, `FindUsernamesQuery` (user) |

Les adaptateurs reçoivent un `@Lazy QueryBus` : des handlers de queries dépendent eux-mêmes de ces ports, et le `QueryHandlerBus` a besoin de tous les handlers pour être construit. Sans `@Lazy`, la création des beans tourne en rond.

### Relier deux services par HTTP

Dans les assemblages de service, les mêmes ports sont branchés sur des clients `@HttpExchange` qui appellent les endpoints REST de l'autre service :

| Port | Assemblage | Adaptateur | Appel |
|---|---|---|---|
| `SiteCatalog` | `user-app` | `HttpSiteCatalog` | `GET /api/v1/sites/{id}` (room) |
| `RoomCatalog` | `reservation-app` | `HttpRoomCatalog` | `GET /api/v1/rooms/{id}` (room) |
| `UserDirectory` | `reservation-app` | `HttpUserDirectory` | `GET /api/v1/users/by-username/{username}`, `GET /api/v1/users/usernames?ids=…` (user, rôle `SERVICE`) |

- **Clients :** `@ImportHttpServices` par groupe (`room`, `user`), configurés par `spring.http.serviceclient.<groupe>.base-url`, `connect-timeout` (1 s) et `read-timeout` (2 s). Les URL viennent de `ROOM_SERVICE_URL` et `USER_SERVICE_URL`.
- **Jeton :** chaque appel porte un jeton de service obtenu chez Keycloak en `client_credentials` (`@ClientRegistrationId("meetspace-service")`, client `KEYCLOAK_CLIENT_ID`, rôle `SERVICE`). Spring le met en cache jusqu'à son expiration.
- **`RemoteCall` :** enveloppe chaque appel. Un `404` devient `Optional.empty()`. Une erreur réseau, un timeout, `502`, `503` ou `504` sont rejoués deux fois (100 ms puis 200 ms), puis traduits en `RemoteServiceUnavailableException`. Les autres erreurs (`401`, `403`, `400`…) ne sont pas rejouées : elles signalent une configuration fausse et sont loguées en `ERROR`.
- L'adaptateur traduit `RemoteServiceUnavailableException` en l'exception métier du module (`RoomServiceUnavailableException`, `UserServiceUnavailableException`, `ExternalServiceUnavailableException`), donc la même réponse `503` qu'avec le repli `Unavailable…`.
- Les appels sont des lectures, donc rejouables sans risque. Les écritures entre services passent par les événements (RabbitMQ), jamais par HTTP.

## 7. Base de données

- Chaque module range ses migrations dans son propre `db/migration`, sans clé étrangère vers un autre module. Une application ne lit donc que les migrations de `bootstrap-core` et des modules présents sur son classpath.
- Le monolithe a une seule base (`meetspace`) et un seul historique Flyway : un numéro de version reste unique dans tout le dépôt (`V1`, `V8` room ; `V2` user ; `V3`, `V5`, `V6` reservation ; `V4`, `V7`, `V9` bootstrap-core).
- Un service a sa base et son utilisateur MySQL, qui n'a de droits que sur elle : `meetspace_room` (`room_service`), `meetspace_reservation` (`reservation_service`), `meetspace_user` (`user_service`). Son historique Flyway saute les versions des autres modules (room : 1, 4, 7, 8, 9), ce que Flyway accepte tant que l'ordre reste croissant.
- `mysql/init/01-create-service-databases.sh` crée ces trois bases au premier démarrage du conteneur MySQL, avec les mots de passe `ROOM_DB_PASSWORD`, `RESERVATION_DB_PASSWORD` et `USER_DB_PASSWORD` du `.env`. Il est idempotent ; sur un volume existant : `podman exec meetspace-mysql bash /docker-entrypoint-initdb.d/01-create-service-databases.sh`.
- Le test `*ApplicationTest` de chaque module vérifie que sa base ne contient que ses tables et celles du socle.
- Adminer (`podman compose up -d adminer`) sert sur `http://localhost:8085` (`ADMINER_PORT`), serveur `mysql` prérempli. Pour le monolithe : `MYSQL_USER` et `MYSQL_PASSWORD`, base `meetspace`. Pour un service : son utilisateur (`room_service`, `user_service`, `reservation_service`) avec le mot de passe correspondant du `.env`. Il n'écoute que sur `127.0.0.1`.
- Les `Instant` sont stockés en UTC (`datetime(6)`). Les lectures JDBC utilisent un `Calendar` UTC.
- `BaseModel` porte l'identifiant, `created_at`, `updated_at` et `deleted_at` (soft delete) ; `VersionModel` y ajoute la version de verrouillage optimiste.

## 8. Santé et arrêt

Configurés une fois dans `bootstrap-core/application.yaml`, pour tous les profils.

| Sonde | Groupe | Rôle | Si DOWN |
|---|---|---|---|
| `GET /actuator/health/liveness` | `livenessState` | Le processus est-il sain ? | L'orchestrateur redémarre l'instance |
| `GET /actuator/health/readiness` | `readinessState`, `db`, `rabbit` | L'instance peut-elle recevoir du trafic ? | `503` : l'instance est retirée du load balancer, sans redémarrage |

- **La liveness ne dépend d'aucune ressource externe.** Une panne MySQL ou RabbitMQ ferait sinon redémarrer toutes les instances en boucle, sans rien réparer.
- **La readiness couvre MySQL et RabbitMQ**, comme l'exige le cahier des charges. Contrepartie assumée : une panne du broker retire l'instance du trafic, alors que l'outbox permettrait d'accepter les écritures et de publier plus tard. Pour l'éviter, il suffit de retirer `rabbit` du groupe et de surveiller RabbitMQ (et l'âge de l'outbox) par une alerte.
- Les sondes sont **publiques** et ne révèlent rien (`show-details` et `show-components` à `never`) : le corps est seulement `{"status":"UP"}` ou `{"status":"DOWN"}`. Seul `health` est exposé sur le web.
- **Arrêt propre** (`server.shutdown: graceful`, 30 s par phase) : la readiness passe à `REFUSING_TRAFFIC`, les requêtes en cours se terminent, puis les consommateurs AMQP s'arrêtent (`SmartLifecycle`, arrêtés en premier).

## 9. Observabilité (OpenTelemetry)

Socle : `spring-boot-starter-opentelemetry` (Micrometer Tracing avec le bridge OTel, SDK OTel, export OTLP), sans agent Java. Les trois signaux partent en **OTLP/HTTP** vers `${OTEL_EXPORTER_OTLP_ENDPOINT:http://localhost:4318}` (`/v1/traces`, `/v1/metrics`, `/v1/logs`), avec les attributs de ressource `service.name` (= `spring.application.name`) et `deployment.environment.name` (`MEETSPACE_ENVIRONMENT`).

| Signal | Source | Détail |
|---|---|---|
| Traces | Observations Spring (HTTP serveur, `RabbitTemplate`, listeners AMQP) + span `outbox relay <type>` | Propagation **W3C** (`traceparent`). Échantillonnage `MEETSPACE_TRACING_SAMPLING_PROBABILITY` (1.0 par défaut), qui suit la décision du parent |
| Métriques | Micrometer → `micrometer-registry-otlp`, toutes les 30 s | `http.server.requests` avec histogramme (p95/p99 calculables), `spring.rabbit.*`, `meetspace.outbox.pending`, `meetspace.outbox.parked`, `meetspace.outbox.oldest.age` |
| Logs | `logback-spring.xml` : console + `OpenTelemetryAppender` | La console affiche `[traceId-spanId]` ; l'appender (`opentelemetry-logback-appender-1.0`, version **alpha** figée sur le SDK géré par Boot) est installé par `OpenTelemetryAppenderInstaller` |

**Bruit exclu** : les sondes `/actuator/**`, la chaîne Spring Security (`management.observations.enable.spring.security`) et les polls `@Scheduled` (`tasks.scheduled.execution`) ne produisent ni trace ni métrique d'observation. Sans cela, chaque sonde Kubernetes et chaque poll du relais (1 s) créeraient une trace.

### Une trace à travers l'outbox

L'outbox découple le commit de l'envoi : sans traitement, la trace de la requête s'arrêterait à l'insert, et le consumer démarrerait une trace orpheline.

```
POST /reservations (SERVER) ─┐ traceparent capturé dans outbox_events.trace_context (V9, JSON, nullable)
                             └─ … relais, plus tard, autre thread …
outbox relay reservation.created ── enfant du contexte stocké
  └─ meetspace.events send (PRODUCER, RabbitTemplate observé) ── injecte traceparent dans l'en-tête AMQP
       └─ room.reservation-events receive (CONSUMER, container observé) ── logs, inbox et commande sous le même traceId
```

- `TraceContextPropagation` (`Tracer` + `Propagator` de Micrometer, donc indépendant du fournisseur) capture le contexte courant et reprend une trace à partir d'un contexte stocké. Sans tracer (tests), il retombe sur des no-op.
- Un événement écrit hors requête (job planifié) a un `trace_context` nul : le relais ouvre alors une nouvelle trace.
- Le délai commit → envoi est visible dans Tempo, entre la fin du span HTTP et le début du span `outbox relay`.

### Corrélation côté client

- `TraceIdFilter` ajoute `X-Trace-Id` à chaque réponse.
- Toute erreur Problem Details porte une propriété `traceId`, qu'elle vienne d'un module ou de la chaîne de sécurité (`401`, `403`). Le support retrouve la trace et les logs à partir d'une erreur.

### Local : Grafana

`docker compose up -d observability` lance `grafana/otel-lgtm` (Collector OTel, Tempo, Loki, Prometheus, Grafana) : Grafana sur `http://localhost:3000`, OTLP sur `4317` (gRPC) et `4318` (HTTP). En test, les trois exports sont désactivés ; `MonolithReservationE2ETest` active le tracing (`@AutoConfigureTracing`) avec un `InMemorySpanExporter`.

**Données personnelles** : aucun attribut de span, baggage ou log exporté ne doit contenir de nom, d'email ou de token ; seuls des identifiants techniques (`reservationId`, `eventId`) y figurent.

**Non retenu** : les spans JDBC (`datasource-micrometer`), jugés trop volumineux pour leur valeur à ce stade.

## 10. Utilisateurs connus d'un service : la projection `known_users`

room-service et reservation-service n'ont pas la table `users`. Pour identifier l'appelant et refuser un compte désactivé (§5.2 du cahier des charges) sans appeler user-service à chaque requête, ils tiennent une copie locale alimentée par les événements `user.*`.

- **Activation** : une seule propriété, `meetspace.users-projection.queue` (par exemple `room.user-events`). Sans elle, rien n'existe : ni table, ni consommateur, ni filtre. Le monolithe et user-service ne la définissent pas.
- **Table** : `known_users (id, username, active, last_sequence)`, migration `V10` rangée dans `db/projection/users`, ajoutée aux emplacements Flyway par un `FlywayConfigurationCustomizer` seulement quand la projection est active.
- **Consommation** : `KnownUserHandler` traite `user.registered`, `user.activated` (actif) et `user.deactivated` (inactif) sur la queue configurée, avec l'inbox, la DLQ et le consommateur unique du §5. Chaque événement porte `userId` et `username` : il écrit l'état complet par un upsert gardé par `last_sequence`. Un événement plus ancien que l'état connu est ignoré, et un rejeu dans le désordre (après une DLQ) converge.
- **Filtre** : `ProjectedUserFilter` répond comme `AuthenticatedUserFilter` : `403 PROFILE_NOT_FOUND` pour un utilisateur inconnu, `403 ACCOUNT_DISABLED` pour un compte désactivé, sinon il pose `AuthenticatedUser.ID_ATTRIBUTE`. Un token de service passe sans profil.
- **Limite** : un compte tout juste inscrit est inconnu du service pendant le temps de propagation de l'événement (quelques millisecondes en local).
- **Tests** : `UsersProjectionE2ETest` (module room) démarre une base dédiée, consomme des événements réels et appelle des endpoints : enregistré, inconnu, désactivé puis réactivé, événement en retard, désactivation reçue avant l'inscription, doublon, message illisible en DLQ, token de service.

## 11. Tests

| Outil | Usage |
|---|---|
| `@E2ETest` | Application complète sur un port aléatoire, `RestTestClient`, profil `test`, base vidée avant chaque test |
| `@JpaIntegrationTest` | Tranche JPA sur MySQL, profil `test`, base vidée avant chaque test |
| `TestJwtConfiguration`, `TestJwts` | JWT signés localement, au format Keycloak |
| `RabbitTestBroker`, `RabbitTestBrokerConfiguration` | Broker RabbitMQ partagé par la JVM de test (Testcontainers, ou broker local si `-Dmeetspace.test.rabbitmq.host` est fourni) |
| `StubHttpServer` | Faux service HTTP (et faux endpoint de jeton Keycloak) pour tester les adaptateurs HTTP : réponses en file par route, réponse lente, requêtes reçues avec leur en-tête `Authorization` |

Le profil `test` utilise MySQL par Testcontainers, coupe le relais de l'outbox, les jobs et les consommateurs d'événements. Un test qui en a besoin les réactive explicitement (`@TestPropertySource`).

Sans Docker, avec MySQL et RabbitMQ locaux :

```bash
./mvnw test -pl reservation \
  -Dspring.datasource.url=jdbc:mysql://localhost:3306/meetspace_test \
  -Dspring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver \
  -Dspring.datasource.username=… -Dspring.datasource.password=… \
  -Dmeetspace.test.rabbitmq.host=localhost
```

Attention aux `@Nested` dans une classe qui démarre des consommateurs : si le contexte n'est pas partagé, deux containers consomment la même queue et faussent les assertions. Les tests de consommation restent donc à plat.

## 12. Lancer les trois services en conteneurs

Le profil compose `services` construit et lance `room-service` (port `8082`), `user-service` (`8083`) et `reservation-service` (`8084`) en plus de MySQL, Keycloak, RabbitMQ et LGTM :

```bash
podman compose --profile services up -d --build
./scripts/smoke-services.sh
```

- **Image :** un seul `Containerfile`, paramétré par `--build-arg SERVICE=room-app|reservation-app|user-app`. L'étape de build compile le seul assemblage et ses dépendances (`-pl bootstrap/$SERVICE -am`), avec un cache Maven monté entre deux builds, puis extrait le jar en couches. L'image finale (`eclipse-temurin:25-jre`) tourne avec l'utilisateur `10001`, sur le port 8080, avec `-XX:MaxRAMPercentage=75`. `.containerignore` (lu par Podman) et `.dockerignore` (lu par le client Docker Compose, même contenu) écartent `.env` du contexte de build.
- **Configuration :** chaque service reçoit sa base et son utilisateur MySQL (§7), et les URL internes du réseau compose (`mysql`, `rabbitmq`, `http://keycloak:8080`, `http://room-service:8080`…). Seules les variables utiles sont transmises : le mot de passe root MySQL n'entre dans aucun service.
- **Émetteur des jetons :** Keycloak signe ses jetons avec l'URL publique (`http://localhost:8180`), alors qu'un conteneur le joint sur `http://keycloak:8080`. Les clés sont donc lues sur `KEYCLOAK_URL` (`jwk-set-uri`), et le claim `iss` est comparé à `KEYCLOAK_ISSUER_URL`, qui vaut `KEYCLOAK_URL` quand il n'est pas défini.
- **Santé :** chaque conteneur est limité à 640 Mo et déclaré `healthy` quand `/actuator/health/readiness` répond `UP` (base et RabbitMQ joignables).
- **Fumée :** `scripts/smoke-services.sh` (bash, `curl`, `jq`) connecte l'admin, crée un site et une salle, inscrit un employé, attend que reservation-service le connaisse par `user.registered`, réserve avec l'admin en invité, puis attend le créneau dans le planning de room-service. Les URL se changent par `ROOM_URL`, `USER_URL` et `RESERVATION_URL`.
- Ne pas lancer le monolithe en même temps que ce profil : il consommerait les mêmes queues `reservation.*` sur le même RabbitMQ.

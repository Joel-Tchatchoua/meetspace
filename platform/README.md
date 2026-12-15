# Plateforme locale : kind sous Podman

`platform/up.sh` crée le cluster `meetspace`, le registry local et Argo CD, puis confie tout le reste à Argo CD via `deploy/root.yaml`. Il est relançable : ce qui existe déjà est gardé. `platform/down.sh` supprime le cluster et le registry, et garde `~/.meetspace/` (dont la sauvegarde de la clé Sealed Secrets).

```bash
export MEETSPACE_GIT_TOKEN=github_pat_…   # lecture seule sur le dépôt
platform/up.sh
```

## Ce que crée `up.sh`

| Élément | Détail |
|---|---|
| Cluster `meetspace` (`kind.yaml`) | kind v0.33.0, nœuds `kindest/node:v1.37.0` épinglés par digest : un control-plane, un worker `ingress-ready` qui porte les ports `127.0.0.1:8080` et `8443` de l'hôte vers les NodePorts `30080` et `30443` de la future Gateway |
| Registry `meetspace-registry` | `registry:2` sur `127.0.0.1:5001`, relié au réseau `kind`. Chaque nœud reçoit `/etc/containerd/certs.d/localhost:5001/hosts.toml`, donc une image `localhost:5001/…` est tirée depuis le registry. Push : `podman push --tls-verify=false localhost:5001/…` | Il ne sert plus au déploiement (images sur GHCR) : il reste pour essayer une image locale.
| Argo CD (`argocd/`) | `install.yaml` v3.6.4 sans Dex ni notifications, appliqué en `--server-side`. Trois réglages : `server.insecure` (le TLS s'arrête à la Gateway), `kustomize.buildOptions: --load-restrictor LoadRestrictionsNone` (pour réutiliser `mysql/init` et `keycloak/realm` sans les copier), et un health check des `Application` (sans lui, Argo CD n'attend pas qu'une vague soit saine avant la suivante). Le dépôt privé est déclaré par le Secret `meetspace-repository`, créé depuis `MEETSPACE_GIT_TOKEN` et jamais commité |
| DNS du cluster | Le résolveur de Podman (`10.89.0.1`) ne répond jamais à deux sortes de requêtes, ce qui fait expirer les résolutions des pods. 1) Les AAAA vers l'extérieur : CoreDNS y répond lui-même par une réponse vide (le cluster est en IPv4 seulement). 2) Les noms suffixés par les domaines de recherche de l'hôte (`dns.podman`, domaines d'entreprise), que les pods essaient en premier à cause de `ndots:5` : CoreDNS répond NXDOMAIN pour ces zones, lues dans le `resolv.conf` du nœud à chaque `up.sh` |
| Clé Sealed Secrets | Restaurée depuis `~/.meetspace/sealed-secrets-key.yaml` si elle existe, avant que le contrôleur démarre : les secrets déjà commités restent déchiffrables après un `down.sh` |
| Application racine | `deploy/root.yaml`, qui crée les Applications de `deploy/apps/` |

Accès à Argo CD : `http://argocd.meetspace.localhost:8080` dès que la vague 3 est synchronisée. Avant, `kubectl -n argocd port-forward svc/argocd-server 8090:80` puis `http://localhost:8090`. Utilisateur `admin`, mot de passe donné par `kubectl -n argocd get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' | base64 -d`.

## Prérequis vérifiés

`up.sh` s'arrête avec la commande à lancer si l'un manque : Podman 5+, machine Podman démarrée et rootful, kind 0.30+, `kubectl`, cgroups v2 (exigés par Kubernetes 1.35+), 8 Go de mémoire, `MEETSPACE_GIT_TOKEN`.

- Les scripts exportent `MSYS_NO_PATHCONV=1` : sans lui, Git Bash réécrit les chemins Linux passés à `podman exec` en chemins Windows.
- `KIND_EXPERIMENTAL_PROVIDER` vaut `podman` par défaut ; `docker` reste possible.
- `kind` et `kubectl` peuvent venir de Podman Desktop (*Settings → CLI Tools*, extension kind) : s'ils ne sont pas dans le `PATH`, `env.sh` les cherche sous `~/.local/share/containers/podman-desktop` (`PODMAN_DESKTOP_HOME` pour un autre dossier) et les ajoute au `PATH` des scripts.

## Ce que gère Argo CD (`deploy/`)

Tout ce qui suit vit dans Git : Argo CD le synchronise (`automated`, `prune`, `selfHeal`), donc une modification manuelle dans le cluster est annulée, et un changement passe par un commit. Les Applications sont ordonnées par vagues (`argocd.argoproj.io/sync-wave`) : une vague ne démarre que lorsque la précédente est saine.

| Vague | Application | Contenu | Pourquoi |
|---|---|---|---|
| 0 | `argocd` | `platform/argocd` | Argo CD se gère lui-même : une montée de version est un commit. `prune: false` pour qu'une erreur de rendu ne le supprime jamais |
| 0 | `sealed-secrets` | contrôleur v0.41.2 (`kube-system`) | Seul moyen de mettre des secrets dans Git : ils y sont chiffrés avec la clé publique du cluster |
| 0 | `envoy-gateway` | Envoy Gateway v1.10.1 et les CRD Gateway API | Implémentation de la Gateway API, qui remplace Ingress |
| 0 | `rabbitmq-operator` | Cluster Operator v2.21.1 | Dernière version sans webhooks : à partir de 2.22, le manifeste exige cert-manager (`Certificate`, `Issuer`), écarté du périmètre. Gère le cycle de vie de RabbitMQ (StatefulSet, config, PVC) à partir d'une seule ressource `RabbitmqCluster` |
| 1 | `secrets` | namespaces `meetspace-infra` et `meetspace`, SealedSecrets | Secrets de l'infra et ceux des services (phase G) |
| 1 | `infra` | MySQL 8.4, RabbitMQ 4.1, Keycloak 26.4, LGTM, dans `meetspace-infra` | Les dépendances des services, comme dans compose |
| 3 | `gateway` | `EnvoyProxy`, `GatewayClass`, `Gateway`, `HTTPRoute` | Point d'entrée unique `*.meetspace.localhost:8080` |
| 4 | `services` | `deploy/services/overlays/local`, namespace `meetspace` | Les trois services (section suivante) |

Les manifestes tiers sont référencés par URL de release épinglée, jamais copiés : la version se lit dans un seul fichier.

### Réseau

Le worker expose son NodePort `30080` sur `127.0.0.1:8080` (`kind.yaml`). Le Service d'Envoy est un `NodePort` fixé à `30080` avec `externalTrafficPolicy: Cluster`, pour répondre quel que soit le nœud qui porte le pod Envoy. La Gateway écoute `*.meetspace.localhost`, que les navigateurs et `curl` résolvent vers `127.0.0.1` sans toucher au fichier `hosts` :

| URL | Cible |
|---|---|
| `http://argocd.meetspace.localhost:8080` | `argocd/argocd-server` |
| `http://auth.meetspace.localhost:8080` | `meetspace-infra/keycloak` (l'émetteur des jetons) |
| `http://grafana.meetspace.localhost:8080` | `meetspace-infra/lgtm` |
| `http://api.meetspace.localhost:8080` | les trois services, selon le chemin (section suivante) |

### Infra (`deploy/platform/infra`)

| Composant | Forme | Mémoire (requête / limite) | Détail |
|---|---|---|---|
| MySQL | StatefulSet, PVC 2 Gi | 512 / 640 Mi | Même script d'init que compose (`mysql/init`), qui crée aussi la base `keycloak` quand `KEYCLOAK_DB_PASSWORD` est fourni |
| RabbitMQ | `RabbitmqCluster`, PVC 1 Gi | 384 / 512 Mi | Utilisateur fourni par le secret `rabbitmq-default-user` (`secretBackend.externalSecret`), pour que les services, dans un autre namespace, reçoivent les mêmes identifiants |
| Keycloak | Deployment, mode `start` sur MySQL | 640 / 768 Mi | Même realm que compose (`keycloak/realm`). `KC_HOSTNAME=http://auth.meetspace.localhost:8080`, `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` pour les appels internes |
| LGTM | Deployment, sans persistance | 512 / 768 Mi | Grafana, Tempo, Loki, Prometheus, OTLP sur `lgtm:4317/4318` |

Budget : environ 2,7 Go de limites pour l'infra, 1 Go pour Argo CD et les opérateurs, 1,5 Go pour Kubernetes lui-même. Il reste environ 2 Go sur les 8 Go de la machine Podman pour les trois services de la phase G.

### Secrets (`platform/seal-secrets.sh`)

Le script génère tous les mots de passe une seule fois, les chiffre avec la clé publique du contrôleur et écrit `deploy/platform/secrets/*.sealed.yaml`. `kubeseal` tourne dans un conteneur (`docker.io/bitnami/sealed-secrets-kubeseal:0.41.2`) : rien à installer. Aucun mot de passe ne passe en argument de commande ni n'est écrit en clair sur le disque.

| Secret | Namespace | Contenu |
|---|---|---|
| `mysql-credentials` | `meetspace-infra` | root, un mot de passe par base de service, base Keycloak |
| `keycloak-credentials` | `meetspace-infra` | admin Keycloak, base Keycloak, secret du client `meetspace-backend`, admin MeetSpace |
| `rabbitmq-default-user` | `meetspace-infra` | utilisateur `meetspace` |
| `room-`, `reservation-`, `user-service-credentials` | `meetspace` | base du service, RabbitMQ, secret du client : consommés en phase G |

Le script refuse de tourner si des secrets scellés existent déjà : de nouveaux mots de passe ne correspondraient plus à ceux que MySQL et RabbitMQ gardent dans leurs volumes. Il sauvegarde la clé privée du contrôleur dans `~/.meetspace/sealed-secrets-key.yaml` (droits `600`) : sans elle, un cluster recréé ne peut plus déchiffrer ce qui est dans Git.

## Premier lancement

```bash
export MEETSPACE_GIT_TOKEN=github_pat_…
platform/up.sh                      # cluster, registry, Argo CD, application racine
kubectl get applications -n argocd  # vague 0 Synced/Healthy, secrets et infra en attente
platform/seal-secrets.sh            # génère et scelle les secrets
git add deploy/platform/secrets && git commit -m "Seal platform secrets" && git push
kubectl get applications -n argocd -w   # infra puis gateway passent Healthy
```

Les lancements suivants (`down.sh` puis `up.sh`) n'ont pas besoin de `seal-secrets.sh` : la clé est restaurée et les secrets commités se déchiffrent.

Les Applications suivent la branche `develop` (`targetRevision`). `main` est la prod : on n'y arrive que par une PR `develop → main` à CI verte, puis un tag `vX.Y.Z`. Elle n'a pas de déploiement.

## Les services (`deploy/services`)

`base/room`, `base/user` et `base/reservation` décrivent chacun un Deployment, un Service et une ConfigMap ; `overlays/local` ajoute ce qui dépend de ce cluster : les adresses de l'infra, l'émetteur public de Keycloak, les images du registry local et les routes.

| Élément | Choix | Pourquoi |
|---|---|---|
| Deployment | 1 réplica, image du `Containerfile`, utilisateur 10001, racine en lecture seule (`/tmp` en `emptyDir`), aucune capacité Linux | Le conteneur ne peut ni écrire hors de `/tmp` ni élever ses droits |
| Sondes | démarrage jusqu'à 5 min sur `liveness`, puis `readiness` et `liveness` | Spring et Flyway démarrent lentement sur un worker chargé ; `readiness` retire le pod du Service sans le redémarrer |
| Arrêt | `terminationGracePeriodSeconds: 45` | Au-dessus des 30 s d'arrêt gracieux de Spring : requêtes et messages en cours se terminent |
| Mémoire | 512 Mi demandés, 640 Mi au plus | Comme dans compose ; la JVM prend 75 % de la limite |
| Configuration | ConfigMap commune (`meetspace-services-config`), ConfigMap par service (base, URL des autres services), Secret par service | Les secrets ont été scellés en phase F (`*-service-credentials`) |
| Keycloak | `KEYCLOAK_URL` interne pour les clés et les jetons de service, `KEYCLOAK_ISSUER_URL=http://auth.meetspace.localhost:8080` | Le jeton porte l'émetteur public, même obtenu en interne : le service le vérifie tel quel |

Routes sur `http://api.meetspace.localhost:8080` :

| Préfixe | Service |
|---|---|
| `/api/v1/sites`, `/api/v1/rooms` | room |
| `/api/v1/auth`, `/api/v1/profile`, `/api/v1/users` | user |
| `/api/v1/reservations`, `/api/v1/admin` | reservation |

Swagger de chaque service, sur la même adresse :

| Service | Swagger |
|---|---|
| room | `http://api.meetspace.localhost:8080/docs/room/swagger-ui/index.html` |
| user | `http://api.meetspace.localhost:8080/docs/user/swagger-ui/index.html` |
| reservation | `http://api.meetspace.localhost:8080/docs/reservation/swagger-ui/index.html` |

Sous `/docs/<service>`, seuls `swagger-ui`, `v3/api-docs` et `api` passent : la route retire le préfixe et ajoute `X-Forwarded-Prefix` et `X-Forwarded-Port: 8080` (sans ce dernier, Spring retombe sur le port 80 dès qu'Envoy envoie `X-Forwarded-Proto`), que Spring lit (`SERVER_FORWARD_HEADERS_STRATEGY=framework`) pour que Swagger et *Try it out* utilisent l'adresse préfixée. Les trois Swagger partagent l'origine, donc le jeton collé dans *Authorize* vaut pour les trois.

L'actuator n'est pas exposé par la Gateway : `kubectl -n meetspace port-forward svc/room-service 8082:8080` pour y accéder. Toutes les routes acceptent 60 s par requête (15 s par défaut chez Envoy).

### Déploiement continu (`.github/workflows/ci.yml`)

À chaque push sur `develop` :

1. **tests** : `mvnw verify`, toute la suite.
2. **manifests** : rendu Kustomize de chaque dossier validé par `kubeconform`, puis `shellcheck` sur les scripts.
3. **images** : les trois images sont construites depuis le commit, taguées avec son SHA (12 caractères) et publiées sur `ghcr.io/joel-tchatchoua/meetspace/<service>-service`.
4. **release** : la CI écrit ce tag dans `overlays/local/kustomization.yaml` et commite `Release <sha> [skip ci]` sur `develop`.
5. Argo CD voit le commit (sondage toutes les 3 min) et déploie. L'infra (`deploy/platform`) suit le même chemin, sans image à construire.

Une PR vers `develop` ou `main` ne lance que **tests** et **manifests**.

Les images sont **publiques** : le cluster les tire sans secret. Au premier passage, GHCR crée chaque paquet en privé : passe-les une fois en public (*Package settings → Change visibility*).

Revenir en arrière : `git revert` du commit de release, puis `git push` sur `develop`.

### Vérifier à travers la Gateway

```bash
kubectl -n argocd annotate application services argocd.argoproj.io/refresh=hard --overwrite
kubectl get pods -n meetspace -w
API_URL=http://api.meetspace.localhost:8080 \
MEETSPACE_ADMIN_PASSWORD=$(kubectl -n meetspace-infra get secret keycloak-credentials -o jsonpath='{.data.MEETSPACE_ADMIN_PASSWORD}' | base64 -d) \
  scripts/smoke-services.sh
```

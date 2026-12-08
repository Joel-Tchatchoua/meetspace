# Plateforme locale : kind sous Podman

`platform/up.sh` crée le cluster `meetspace`, le registry local et Argo CD. Il est relançable : ce qui existe déjà est gardé. `platform/down.sh` supprime le cluster et le registry, et garde `~/.meetspace/`.

```bash
export MEETSPACE_GIT_TOKEN=github_pat_…   # lecture seule sur le dépôt
platform/up.sh
```

## Ce que crée `up.sh`

| Élément | Détail |
|---|---|
| Cluster `meetspace` (`kind.yaml`) | kind v0.33.0, nœuds `kindest/node:v1.37.0` épinglés par digest : un control-plane, un worker `ingress-ready` qui porte les ports `127.0.0.1:8080` et `8443` de l'hôte vers les NodePorts `30080` et `30443` de la future Gateway |
| Registry `meetspace-registry` | `registry:2` sur `127.0.0.1:5001`, relié au réseau `kind`. Chaque nœud reçoit `/etc/containerd/certs.d/localhost:5001/hosts.toml`, donc une image `localhost:5001/…` est tirée depuis le registry. Push : `podman push --tls-verify=false localhost:5001/…` |
| Argo CD (`argocd/`) | `install.yaml` v3.6.4 sans Dex ni notifications, appliqué en `--server-side`. Le dépôt privé est déclaré par le Secret `meetspace-repository`, créé depuis `MEETSPACE_GIT_TOKEN` et jamais commité |

Accès à Argo CD : `kubectl -n argocd port-forward svc/argocd-server 8090:443`, puis `https://localhost:8090` (utilisateur `admin`, mot de passe affiché par `up.sh`).

## Prérequis vérifiés

`up.sh` s'arrête avec la commande à lancer si l'un manque : Podman 5+, machine Podman démarrée et rootful, kind 0.30+, `kubectl`, cgroups v2 (exigés par Kubernetes 1.35+), 8 Go de mémoire, `MEETSPACE_GIT_TOKEN`.

- Les scripts exportent `MSYS_NO_PATHCONV=1` : sans lui, Git Bash réécrit les chemins Linux passés à `podman exec` en chemins Windows.
- `KIND_EXPERIMENTAL_PROVIDER` vaut `podman` par défaut ; `docker` reste possible.
- `kind` et `kubectl` peuvent venir de Podman Desktop (*Settings → CLI Tools*, extension kind) : s'ils ne sont pas dans le `PATH`, `env.sh` les cherche sous `~/.local/share/containers/podman-desktop` (`PODMAN_DESKTOP_HOME` pour un autre dossier) et les ajoute au `PATH` des scripts.
